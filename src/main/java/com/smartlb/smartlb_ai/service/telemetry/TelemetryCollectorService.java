package com.smartlb.smartlb_ai.service.telemetry;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Service that collects real-time proxy request measurements in-memory
 * and periodically flushes aggregated windows to PostgreSQL.
 */
@Service
@Slf4j
public class TelemetryCollectorService {

    private final SmartLbProperties properties;
    private final TelemetryAggregateRepository telemetryAggregateRepository;
    private final org.springframework.beans.factory.ObjectProvider<com.smartlb.smartlb_ai.service.billing.UsageMeteringService> usageMeteringServiceProvider;

    public TelemetryCollectorService(
        SmartLbProperties properties,
        TelemetryAggregateRepository telemetryAggregateRepository
    ) {
        this(properties, telemetryAggregateRepository, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public TelemetryCollectorService(
        SmartLbProperties properties,
        TelemetryAggregateRepository telemetryAggregateRepository,
        org.springframework.beans.factory.ObjectProvider<com.smartlb.smartlb_ai.service.billing.UsageMeteringService> usageMeteringServiceProvider
    ) {
        this.properties = properties;
        this.telemetryAggregateRepository = telemetryAggregateRepository;
        this.usageMeteringServiceProvider = usageMeteringServiceProvider;
    }

    private final AtomicReference<ConcurrentHashMap<String, WindowMetricsAccumulator>> activeAccumulators =
        new AtomicReference<>(new ConcurrentHashMap<>());
    private volatile Instant currentWindowStart = Instant.now();

    private final ConcurrentHashMap<String, CompletedWindowMetrics> recentCompletedWindows =
        new ConcurrentHashMap<>();

    public record CompletedWindowMetrics(
        Long tenantId,
        Long websiteId,
        Long backendId,
        long totalRequests,
        long successfulRequests,
        long errorCount,
        double avgLatencyMs,
        double p95LatencyMs,
        Instant windowStart,
        Instant windowEnd
    ) {}

    /**
     * Record a raw request measurement into the active window accumulator.
     */
    public void recordRequest(RequestTelemetryEvent event) {
        if (!properties.getTelemetry().isEnabled() || event == null) {
            return;
        }

        try {
            String key = String.format("%d:%d:%d", event.getTenantId(), event.getWebsiteId(), event.getBackendId());
            WindowMetricsAccumulator accumulator = activeAccumulators.get().computeIfAbsent(
                key,
                k -> new WindowMetricsAccumulator(event.getTenantId(), event.getWebsiteId(), event.getBackendId())
            );
            accumulator.record(event);
        } catch (Exception e) {
            // Telemetry failure must NEVER break proxy request forwarding
            log.error("Failed to record request telemetry: {}", e.getMessage());
        }
    }

    /**
     * Scheduled flush of in-memory accumulators to PostgreSQL.
     */
    @Scheduled(
        fixedDelayString = "${smartlb.telemetry.aggregation-interval-ms:10000}",
        initialDelayString = "${smartlb.telemetry.initial-delay-ms:5000}"
    )
    public void flushAggregates() {
        if (!properties.getTelemetry().isEnabled()) {
            return;
        }

        Instant windowEnd = Instant.now();
        Instant windowStart = this.currentWindowStart;

        // Atomically swap in a new empty accumulator map
        ConcurrentHashMap<String, WindowMetricsAccumulator> previousAccumulators =
            activeAccumulators.getAndSet(new ConcurrentHashMap<>());
        this.currentWindowStart = windowEnd;

        if (previousAccumulators.isEmpty()) {
            return;
        }

        long windowDurationSec = Math.max(1, Duration.between(windowStart, windowEnd).toSeconds());
        List<TelemetryAggregate> aggregatesToSave = new ArrayList<>();

        for (Map.Entry<String, WindowMetricsAccumulator> entry : previousAccumulators.entrySet()) {
            WindowMetricsAccumulator acc = entry.getValue();
            long total = acc.getTotalRequests().get();
            if (total == 0) {
                continue;
            }

            List<Long> sortedLatencies = acc.getSortedLatencies();
            double avgLatency = (double) acc.getLatencySumMs().get() / total;
            double p50 = WindowMetricsAccumulator.calculatePercentile(sortedLatencies, 50.0);
            double p95 = WindowMetricsAccumulator.calculatePercentile(sortedLatencies, 95.0);
            double p99 = WindowMetricsAccumulator.calculatePercentile(sortedLatencies, 99.0);
            long minLatency = sortedLatencies.isEmpty() ? 0 : sortedLatencies.get(0);
            long maxLatency = sortedLatencies.isEmpty() ? 0 : sortedLatencies.get(sortedLatencies.size() - 1);
            double rps = (double) total / windowDurationSec;

            TelemetryAggregate aggregate = TelemetryAggregate.builder()
                .tenantId(acc.getTenantId())
                .websiteId(acc.getWebsiteId())
                .backendId(acc.getBackendId())
                .windowStart(windowStart)
                .windowEnd(windowEnd)
                .totalRequests(total)
                .successfulRequests(acc.getSuccessfulRequests().get())
                .error4xxCount(acc.getError4xxCount().get())
                .error5xxCount(acc.getError5xxCount().get())
                .timeoutCount(acc.getTimeoutCount().get())
                .connectionFailureCount(acc.getConnectionFailureCount().get())
                .avgLatencyMs(avgLatency)
                .p50LatencyMs(p50)
                .p95LatencyMs(p95)
                .p99LatencyMs(p99)
                .minLatencyMs(minLatency)
                .maxLatencyMs(maxLatency)
                .requestsPerSec(rps)
                .build();

            long errors = acc.getError4xxCount().get() + acc.getError5xxCount().get()
                + acc.getTimeoutCount().get() + acc.getConnectionFailureCount().get();

            recentCompletedWindows.put(entry.getKey(), new CompletedWindowMetrics(
                acc.getTenantId(),
                acc.getWebsiteId(),
                acc.getBackendId(),
                total,
                acc.getSuccessfulRequests().get(),
                errors,
                avgLatency,
                p95,
                windowStart,
                windowEnd
            ));

            aggregatesToSave.add(aggregate);

            // Meter usage towards tenant subscription
            if (usageMeteringServiceProvider != null) {
                usageMeteringServiceProvider.ifAvailable(meteringService -> {
                    meteringService.recordUsage(
                        acc.getTenantId(),
                        total,
                        acc.getSuccessfulRequests().get(),
                        errors,
                        total * 1024L // Estimated bandwidth
                    );
                });
            }
        }

        if (!aggregatesToSave.isEmpty()) {
            try {
                telemetryAggregateRepository.saveAll(aggregatesToSave);
                log.debug("Persisted {} telemetry aggregates for window [{} -> {}]",
                    aggregatesToSave.size(), windowStart, windowEnd);
            } catch (Exception e) {
                // Database outage must not crash the application
                log.error("Failed to persist telemetry aggregates: {}", e.getMessage());
            }
        }
    }

    /**
     * Retrieve the most recent completed window metrics for a specific backend.
     */
    public java.util.Optional<CompletedWindowMetrics> getRecentCompletedMetrics(Long tenantId, Long websiteId, Long backendId) {
        if (tenantId == null || websiteId == null || backendId == null) {
            return java.util.Optional.empty();
        }
        String key = String.format("%d:%d:%d", tenantId, websiteId, backendId);
        return java.util.Optional.ofNullable(recentCompletedWindows.get(key));
    }

    /**
     * Retrieve the currently active in-flight accumulator for a specific backend.
     */
    public java.util.Optional<WindowMetricsAccumulator> getActiveAccumulator(Long tenantId, Long websiteId, Long backendId) {
        if (tenantId == null || websiteId == null || backendId == null) {
            return java.util.Optional.empty();
        }
        String key = String.format("%d:%d:%d", tenantId, websiteId, backendId);
        return java.util.Optional.ofNullable(activeAccumulators.get().get(key));
    }

    /**
     * Clears cached completed window metrics. Useful for testing.
     */
    public void clearRecentCompletedMetrics() {
        recentCompletedWindows.clear();
    }

    /**
     * Daily retention cleanup of old telemetry aggregates based on smartlb.telemetry.retention-days.
     */
    @Scheduled(cron = "${smartlb.telemetry.retention-cron:0 0 2 * * *}")
    @Transactional
    public void cleanupOldTelemetry() {
        int retentionDays = properties.getTelemetry().getRetentionDays();
        Instant cutoff = Instant.now().minus(Duration.ofDays(retentionDays));
        try {
            int deleted = telemetryAggregateRepository.deleteOldTelemetryAggregates(cutoff);
            log.info("Retention cleanup: purged {} telemetry records older than {}", deleted, cutoff);
        } catch (Exception e) {
            log.error("Error during telemetry retention cleanup: {}", e.getMessage());
        }
    }
}
