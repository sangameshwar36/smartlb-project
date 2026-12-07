package com.smartlb.smartlb_ai.service.ml;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionRequest;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionResponse;
import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service that manages workload predictions for registered websites.
 * Implements bounded, thread-safe in-memory caching to prevent blocking the proxy forwarding path.
 */
@Service
@Slf4j
public class WorkloadPredictionService {

    private final SmartLbProperties properties;
    private final WorkloadPredictionClient predictionClient;
    private final TelemetryAggregateRepository telemetryAggregateRepository;
    private final WebsiteRepository websiteRepository;
    private final ModelEvaluationService modelEvaluationService;

    private final ConcurrentHashMap<Long, CachedPrediction> predictionCache = new ConcurrentHashMap<>();

    public record CachedPrediction(
        WorkloadPredictionResponse prediction,
        Instant cachedAt,
        Instant expiresAt
    ) {
        public boolean isExpired() {
            return Instant.now().isAfter(expiresAt);
        }
    }

    public WorkloadPredictionService(
        SmartLbProperties properties,
        WorkloadPredictionClient predictionClient,
        TelemetryAggregateRepository telemetryAggregateRepository,
        WebsiteRepository websiteRepository
    ) {
        this(properties, predictionClient, telemetryAggregateRepository, websiteRepository, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public WorkloadPredictionService(
        SmartLbProperties properties,
        WorkloadPredictionClient predictionClient,
        TelemetryAggregateRepository telemetryAggregateRepository,
        WebsiteRepository websiteRepository,
        @org.springframework.beans.factory.annotation.Autowired(required = false) ModelEvaluationService modelEvaluationService
    ) {
        this.properties = properties;
        this.predictionClient = predictionClient;
        this.telemetryAggregateRepository = telemetryAggregateRepository;
        this.websiteRepository = websiteRepository;
        this.modelEvaluationService = modelEvaluationService;
    }

    /**
     * Retrieve the latest valid workload prediction for a website.
     * Uses cached predictions in $O(1)$ memory time to avoid blocking proxy requests.
     */
    public Optional<WorkloadPredictionResponse> getLatestPrediction(Long websiteId) {
        if (!properties.getMl().isEnabled() || websiteId == null) {
            return Optional.empty();
        }

        // 1. Check in-memory cache for valid, unexpired prediction
        CachedPrediction cached = predictionCache.get(websiteId);
        if (cached != null && !cached.isExpired()) {
            return Optional.of(cached.prediction());
        }

        // 2. Fetch or refresh prediction on cache miss
        return refreshPrediction(null, websiteId);
    }

    /**
     * Retrieve or refresh prediction given tenant and website identifiers.
     */
    public Optional<WorkloadPredictionResponse> getLatestPrediction(Long tenantId, Long websiteId) {
        if (!properties.getMl().isEnabled() || websiteId == null) {
            return Optional.empty();
        }

        CachedPrediction cached = predictionCache.get(websiteId);
        if (cached != null && !cached.isExpired()) {
            return Optional.of(cached.prediction());
        }

        return refreshPrediction(tenantId, websiteId);
    }

    private Optional<WorkloadPredictionResponse> refreshPrediction(Long tenantId, Long websiteId) {
        try {
            Long effectiveTenantId = tenantId;
            if (effectiveTenantId == null) {
                effectiveTenantId = websiteRepository.findById(websiteId)
                    .map(w -> w.getTenant().getId())
                    .orElse(null);
            }

            if (effectiveTenantId == null) {
                return Optional.empty();
            }

            // Collect recent request rates for website over past 10 minutes
            Instant end = Instant.now();
            Instant start = end.minus(Duration.ofMinutes(10));

            List<TelemetryAggregate> aggregates = telemetryAggregateRepository
                .findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
                    effectiveTenantId, websiteId, start, end
                );

            List<Double> recentRates = new ArrayList<>();
            if (!aggregates.isEmpty()) {
                // Group by window to sum website-level requests per second
                Map<Instant, Double> rpsByWindow = new TreeMap<>();
                for (TelemetryAggregate agg : aggregates) {
                    rpsByWindow.merge(agg.getWindowStart(), agg.getRequestsPerSec(), Double::sum);
                }
                recentRates.addAll(rpsByWindow.values());
            }

            if (recentRates.isEmpty()) {
                // Cold start: default baseline observation
                recentRates.add(1.0);
            }

            ZonedDateTime utcNow = ZonedDateTime.now(ZoneOffset.UTC);

            WorkloadPredictionRequest request = WorkloadPredictionRequest.builder()
                .tenantId(effectiveTenantId)
                .websiteId(websiteId)
                .recentRequestRates(recentRates)
                .hourOfDay(utcNow.getHour())
                .dayOfWeek(utcNow.getDayOfWeek().getValue() - 1) // 0=Monday, 6=Sunday
                .build();

            Optional<WorkloadPredictionResponse> responseOpt = predictionClient.predictWorkload(request);

            if (responseOpt.isPresent()) {
                WorkloadPredictionResponse response = responseOpt.get();
                int ttlSeconds = Math.max(5, properties.getMl().getCacheTtlSeconds());
                Instant expiresAt = Instant.now().plus(Duration.ofSeconds(ttlSeconds));

                predictionCache.put(websiteId, new CachedPrediction(response, Instant.now(), expiresAt));

                if (modelEvaluationService != null && !recentRates.isEmpty()) {
                    double actualObserved = recentRates.get(recentRates.size() - 1);
                    modelEvaluationService.recordActiveObservation(response.getPredictedRequestRate(), actualObserved);
                    modelEvaluationService.mirrorShadowEvaluationAsync(request, actualObserved);
                }

                return Optional.of(response);
            }

        } catch (Exception e) {
            log.warn("Failed to refresh workload prediction for website {}: {}", websiteId, e.getMessage());
        }

        return Optional.empty();
    }

    /**
     * Manually set a prediction in cache (primarily for deterministic unit testing).
     */
    public void setCachedPrediction(Long websiteId, WorkloadPredictionResponse prediction, int ttlSeconds) {
        if (websiteId != null && prediction != null) {
            Instant expiresAt = Instant.now().plus(Duration.ofSeconds(ttlSeconds));
            predictionCache.put(websiteId, new CachedPrediction(prediction, Instant.now(), expiresAt));
        }
    }

    /**
     * Clears all cached predictions.
     */
    public void clearCache() {
        predictionCache.clear();
    }
}
