package com.smartlb.smartlb_ai.service.telemetry;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service that synthesizes real-time operational telemetry for backend servers.
 * Pulls live concurrency from {@link BackendStateTracker} and in-memory request performance
 * (latency, error rate) from {@link TelemetryCollectorService}.
 *
 * <p>Avoids hot-path database queries and preserves strict tenant isolation.
 */
@Service
@Slf4j
public class BackendTelemetryService {

    private final SmartLbProperties properties;
    private final BackendStateTracker backendStateTracker;
    private final TelemetryCollectorService telemetryCollectorService;
    private final WebsiteRepository websiteRepository;

    private final ConcurrentHashMap<Long, Long> websiteToTenantCache = new ConcurrentHashMap<>();

    public BackendTelemetryService(
        SmartLbProperties properties,
        BackendStateTracker backendStateTracker,
        TelemetryCollectorService telemetryCollectorService,
        WebsiteRepository websiteRepository
    ) {
        this.properties = properties;
        this.backendStateTracker = backendStateTracker;
        this.telemetryCollectorService = telemetryCollectorService;
        this.websiteRepository = websiteRepository;
    }

    /**
     * Retrieve a real-time operational telemetry snapshot for a specific backend under a tenant and website.
     */
    public BackendTelemetrySnapshot getSnapshot(Long tenantId, Long websiteId, Long backendId) {
        int activeRequests = 0;
        if (backendId != null && backendStateTracker.contains(backendId)) {
            activeRequests = backendStateTracker.getActiveRequests(backendId);
        }

        if (tenantId == null || websiteId == null || backendId == null) {
            return BackendTelemetrySnapshot.unavailable(backendId, activeRequests);
        }

        Optional<WindowMetricsAccumulator> activeOpt =
            telemetryCollectorService.getActiveAccumulator(tenantId, websiteId, backendId);
        Optional<TelemetryCollectorService.CompletedWindowMetrics> completedOpt =
            telemetryCollectorService.getRecentCompletedMetrics(tenantId, websiteId, backendId);

        long activeTotal = 0;
        long activeErrors = 0;
        long activeLatencySum = 0;

        if (activeOpt.isPresent()) {
            WindowMetricsAccumulator acc = activeOpt.get();
            activeTotal = acc.getTotalRequests().get();
            activeErrors = acc.getError4xxCount().get() + acc.getError5xxCount().get()
                + acc.getTimeoutCount().get() + acc.getConnectionFailureCount().get();
            activeLatencySum = acc.getLatencySumMs().get();
        }

        int maxStaleness = properties.getIntelligentRouting().getMaxStalenessSeconds();
        boolean completedFresh = false;
        boolean completedStale = false;

        if (completedOpt.isPresent()) {
            TelemetryCollectorService.CompletedWindowMetrics completed = completedOpt.get();
            long ageSec = Duration.between(completed.windowEnd(), Instant.now()).getSeconds();
            if (ageSec <= maxStaleness) {
                completedFresh = true;
            } else {
                completedStale = true;
            }
        }

        // Case 1: Active window has sufficient statistical samples (>= 5 requests)
        if (activeTotal >= 5) {
            double avgLatency = (double) activeLatencySum / activeTotal;
            double errorRate = ((double) activeErrors / activeTotal) * 100.0;
            Double p95 = WindowMetricsAccumulator.calculatePercentile(activeOpt.get().getSortedLatencies(), 95.0);

            return new BackendTelemetrySnapshot(
                backendId,
                activeRequests,
                avgLatency,
                p95,
                errorRate,
                activeTotal,
                Instant.now(),
                true,
                false
            );
        }

        // Case 2: Combine active requests with recent fresh completed window for rolling stability
        if (completedFresh) {
            TelemetryCollectorService.CompletedWindowMetrics completed = completedOpt.get();
            long total = activeTotal + completed.totalRequests();
            if (total > 0) {
                long errors = activeErrors + completed.errorCount();
                double latencySum = activeLatencySum + (completed.avgLatencyMs() * completed.totalRequests());
                double avgLatency = latencySum / total;
                double errorRate = ((double) errors / total) * 100.0;

                return new BackendTelemetrySnapshot(
                    backendId,
                    activeRequests,
                    avgLatency,
                    completed.p95LatencyMs(),
                    errorRate,
                    total,
                    Instant.now(),
                    true,
                    false
                );
            }
        }

        // Case 3: Active window has fewer than 5 requests, but completed window is missing or was empty
        if (activeTotal > 0) {
            double avgLatency = (double) activeLatencySum / activeTotal;
            double errorRate = ((double) activeErrors / activeTotal) * 100.0;
            Double p95 = WindowMetricsAccumulator.calculatePercentile(activeOpt.get().getSortedLatencies(), 95.0);

            return new BackendTelemetrySnapshot(
                backendId,
                activeRequests,
                avgLatency,
                p95,
                errorRate,
                activeTotal,
                Instant.now(),
                true,
                false
            );
        }

        // Case 4: No active traffic, but completed window exists and has expired (stale)
        if (completedStale) {
            TelemetryCollectorService.CompletedWindowMetrics completed = completedOpt.get();
            double errorRate = ((double) completed.errorCount() / Math.max(1, completed.totalRequests())) * 100.0;

            return new BackendTelemetrySnapshot(
                backendId,
                activeRequests,
                completed.avgLatencyMs(),
                completed.p95LatencyMs(),
                errorRate,
                completed.totalRequests(),
                Instant.now(),
                true,
                true // explicitly marked stale
            );
        }

        // Case 5: No traffic recorded whatsoever
        return BackendTelemetrySnapshot.unavailable(backendId, activeRequests);
    }

    /**
     * Retrieve snapshot for a candidate backend given the website context.
     * Resolves tenant ID safely and preserves tenant isolation.
     */
    public BackendTelemetrySnapshot getSnapshot(Long websiteId, BackendServer backend) {
        if (backend == null || backend.getId() == null) {
            return BackendTelemetrySnapshot.unavailable(null, 0);
        }

        Long tenantId = resolveTenantId(websiteId, backend);
        return getSnapshot(tenantId, websiteId, backend.getId());
    }

    /**
     * Retrieve snapshots for a list of candidate backends.
     */
    public List<BackendTelemetrySnapshot> getSnapshots(Long websiteId, List<BackendServer> backends) {
        if (backends == null || backends.isEmpty()) {
            return List.of();
        }

        List<BackendTelemetrySnapshot> snapshots = new ArrayList<>(backends.size());
        for (BackendServer backend : backends) {
            snapshots.add(getSnapshot(websiteId, backend));
        }
        return snapshots;
    }

    private Long resolveTenantId(Long websiteId, BackendServer backend) {
        // Fast-path: check backend entity relationship
        if (backend.getWebsite() != null && backend.getWebsite().getTenant() != null) {
            Long tenantId = backend.getWebsite().getTenant().getId();
            if (websiteId != null && tenantId != null) {
                websiteToTenantCache.put(websiteId, tenantId);
            }
            return tenantId;
        }

        if (websiteId == null) {
            return null;
        }

        // Cache lookup
        Long cachedTenantId = websiteToTenantCache.get(websiteId);
        if (cachedTenantId != null) {
            return cachedTenantId;
        }

        // Fallback: database lookup (executed only once per website lifecycle)
        try {
            return websiteRepository.findById(websiteId)
                .map(w -> {
                    Long tid = w.getTenant().getId();
                    websiteToTenantCache.put(websiteId, tid);
                    return tid;
                })
                .orElse(null);
        } catch (Exception e) {
            log.warn("Unable to resolve tenant ID for website {}: {}", websiteId, e.getMessage());
            return null;
        }
    }
}
