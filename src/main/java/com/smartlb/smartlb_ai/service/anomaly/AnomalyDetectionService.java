package com.smartlb.smartlb_ai.service.anomaly;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.ml.AnomalyPredictionRequest;
import com.smartlb.smartlb_ai.dto.ml.AnomalyPredictionResponse;
import com.smartlb.smartlb_ai.entity.AnomalyRecord;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.repository.AnomalyRecordRepository;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.healing.IncidentResponseService;
import com.smartlb.smartlb_ai.service.ml.AnomalyPredictionClient;
import com.smartlb.smartlb_ai.service.security.RateLimiterService;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import com.smartlb.smartlb_ai.service.telemetry.BackendTelemetryService;
import com.smartlb.smartlb_ai.service.telemetry.BackendTelemetrySnapshot;
import com.smartlb.smartlb_ai.service.telemetry.TelemetryCollectorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Orchestrator service running periodic and on-demand anomaly detection across websites and backends.
 * Synthesizes telemetry baselines, rate limits, and ML Isolation Forest inference.
 */
@Service
public class AnomalyDetectionService {

    private static final Logger log = LoggerFactory.getLogger(AnomalyDetectionService.class);

    private final SmartLbProperties properties;
    private final WebsiteRepository websiteRepository;
    private final BackendServerRepository backendServerRepository;
    private final BaselineService baselineService;
    private final AnomalyScoringEngine scoringEngine;
    private final AnomalyPredictionClient anomalyPredictionClient;
    private final AnomalyRecordRepository anomalyRecordRepository;
    private final IncidentResponseService incidentResponseService;
    private final TelemetryCollectorService telemetryCollectorService;
    private final BackendTelemetryService backendTelemetryService;
    private final BackendStateTracker backendStateTracker;
    private final RateLimiterService rateLimiterService;

    public AnomalyDetectionService(
        SmartLbProperties properties,
        WebsiteRepository websiteRepository,
        BackendServerRepository backendServerRepository,
        BaselineService baselineService,
        AnomalyScoringEngine scoringEngine,
        AnomalyPredictionClient anomalyPredictionClient,
        AnomalyRecordRepository anomalyRecordRepository,
        IncidentResponseService incidentResponseService,
        TelemetryCollectorService telemetryCollectorService,
        BackendTelemetryService backendTelemetryService,
        BackendStateTracker backendStateTracker,
        RateLimiterService rateLimiterService
    ) {
        this.properties = properties;
        this.websiteRepository = websiteRepository;
        this.backendServerRepository = backendServerRepository;
        this.baselineService = baselineService;
        this.scoringEngine = scoringEngine;
        this.anomalyPredictionClient = anomalyPredictionClient;
        this.anomalyRecordRepository = anomalyRecordRepository;
        this.incidentResponseService = incidentResponseService;
        this.telemetryCollectorService = telemetryCollectorService;
        this.backendTelemetryService = backendTelemetryService;
        this.backendStateTracker = backendStateTracker;
        this.rateLimiterService = rateLimiterService;
    }

    /**
     * Evaluate anomalies for a specific website.
     */
    @Transactional
    public List<AnomalyRecord> evaluateWebsite(Long websiteId) {
        if (!properties.getAnomaly().isEnabled() || websiteId == null) {
            return List.of();
        }

        Optional<Website> websiteOpt = websiteRepository.findById(websiteId);
        if (websiteOpt.isEmpty() || websiteOpt.get().getStatus() != WebsiteStatus.ACTIVE) {
            return List.of();
        }

        Website website = websiteOpt.get();
        Long tenantId = website.getTenant().getId();
        List<AnomalyRecord> detectedAnomalies = new ArrayList<>();

        // 1. Compute rolling 1-hour baseline
        TelemetryBaseline baseline = baselineService.computeWebsiteBaseline(tenantId, websiteId, Duration.ofHours(1));

        // 2. Gather aggregate website operational metrics
        List<BackendServer> servers = backendServerRepository.findByWebsite(website);
        double aggregateRps = 0.0;
        double maxLatency = 0.0;
        long totalErrors = 0;
        long totalRequests = 0;
        int totalActive = 0;

        for (BackendServer server : servers) {
            if (backendStateTracker.contains(server.getId())) {
                totalActive += backendStateTracker.getActiveRequests(server.getId());
            }

            var accOpt = telemetryCollectorService.getActiveAccumulator(tenantId, websiteId, server.getId());
            if (accOpt.isPresent()) {
                var acc = accOpt.get();
                long reqs = acc.getTotalRequests().get();
                if (reqs > 0) {
                    aggregateRps += (double) reqs / 10.0;
                    maxLatency = Math.max(maxLatency, (double) acc.getLatencySumMs().get() / reqs);
                    totalRequests += reqs;
                    totalErrors += acc.getError4xxCount().get() + acc.getError5xxCount().get()
                        + acc.getTimeoutCount().get() + acc.getConnectionFailureCount().get();
                }
            }
        }

        double websiteErrorRate = totalRequests > 0 ? ((double) totalErrors / totalRequests) * 100.0 : 0.0;
        long securityRejections = rateLimiterService.getRejectionCount(websiteId);

        // 3. Call ML Anomaly Service
        AnomalyPredictionRequest mlRequest = AnomalyPredictionRequest.builder()
            .tenantId(tenantId)
            .websiteId(websiteId)
            .rps(aggregateRps)
            .avgLatencyMs(maxLatency)
            .errorRatePercent(websiteErrorRate)
            .activeRequests(totalActive)
            .baselineRps(baseline.hasSufficientData() ? baseline.meanRps() : aggregateRps)
            .baselineLatencyMs(baseline.hasSufficientData() ? baseline.meanLatencyMs() : maxLatency)
            .build();

        AnomalyPredictionResponse mlResponse = anomalyPredictionClient.predictAnomaly(mlRequest).orElse(null);

        // 4. Evaluate Website-Level Anomaly
        AnomalyDetectionResult siteResult = scoringEngine.evaluate(
            aggregateRps, maxLatency, maxLatency * 1.5, websiteErrorRate, totalActive,
            baseline, mlResponse, securityRejections
        );

        if (siteResult.isAnomaly()) {
            AnomalyRecord record = AnomalyRecord.builder()
                .tenantId(tenantId)
                .websiteId(websiteId)
                .category(siteResult.category())
                .severity(siteResult.severity())
                .detectionSource(siteResult.detectionSource())
                .metricName(siteResult.metricName())
                .observedValue(siteResult.observedValue())
                .baselineValue(siteResult.baselineValue())
                .deviationPercent(siteResult.deviationPercent())
                .explanation(siteResult.explanation())
                .recommendedAction(siteResult.recommendedAction())
                .modelVersion(siteResult.modelVersion())
                .detectedAt(Instant.now())
                .build();

            record = anomalyRecordRepository.save(record);
            detectedAnomalies.add(record);
            incidentResponseService.handleAnomaly(record, website, null);
        }

        // 5. Evaluate Individual Backend Performance Anomalies
        for (BackendServer server : servers) {
            BackendTelemetrySnapshot snapshot = backendTelemetryService.getSnapshot(tenantId, websiteId, server.getId());
            if (snapshot.available()) {
                double sRps = (double) snapshot.activeRequests(); // relative concurrency proxy
                AnomalyDetectionResult serverResult = scoringEngine.evaluate(
                    sRps, snapshot.avgLatencyMs(), snapshot.p95LatencyMs() != null ? snapshot.p95LatencyMs() : snapshot.avgLatencyMs(),
                    snapshot.errorRatePercent(), snapshot.activeRequests(), baseline, null, 0
                );

                if (serverResult.isAnomaly()) {
                    AnomalyRecord serverRecord = AnomalyRecord.builder()
                        .tenantId(tenantId)
                        .websiteId(websiteId)
                        .backendId(server.getId())
                        .category(serverResult.category())
                        .severity(serverResult.severity())
                        .detectionSource(serverResult.detectionSource())
                        .metricName(serverResult.metricName())
                        .observedValue(serverResult.observedValue())
                        .baselineValue(serverResult.baselineValue())
                        .deviationPercent(serverResult.deviationPercent())
                        .explanation(String.format("Backend %s: %s", server.getName(), serverResult.explanation()))
                        .recommendedAction(serverResult.recommendedAction())
                        .modelVersion(serverResult.modelVersion())
                        .detectedAt(Instant.now())
                        .build();

                    serverRecord = anomalyRecordRepository.save(serverRecord);
                    detectedAnomalies.add(serverRecord);
                    incidentResponseService.handleAnomaly(serverRecord, website, server);
                }
            }
        }

        return detectedAnomalies;
    }
}
