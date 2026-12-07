package com.smartlb.smartlb_ai.service.telemetry;

import java.time.Instant;

/**
 * Immutable snapshot of real-time operational telemetry for an individual backend server.
 * Captures active in-flight requests, observed latency, and error rate.
 *
 * <p>Missing or stale metrics are represented explicitly without fabricating measurements:
 * - Unmeasured latency and error rates are {@code null}.
 * - {@code available} is {@code true} only when telemetry data exists for this backend.
 * - {@code stale} is {@code true} when the most recent observation exceeds the configured staleness threshold.
 */
public record BackendTelemetrySnapshot(
    Long backendId,
    int activeRequests,
    Double avgLatencyMs,
    Double p95LatencyMs,
    Double errorRatePercent,
    Long totalRequestsRecorded,
    Instant observedAt,
    boolean available,
    boolean stale
) {

    /**
     * Checks whether reliable, fresh performance metrics are available for this backend.
     */
    public boolean hasReliableMetrics() {
        return available && !stale && avgLatencyMs != null && errorRatePercent != null;
    }

    /**
     * Factory method creating a snapshot for a backend with unavailable telemetry.
     */
    public static BackendTelemetrySnapshot unavailable(Long backendId, int activeRequests) {
        return new BackendTelemetrySnapshot(
            backendId,
            activeRequests,
            null,
            null,
            null,
            0L,
            Instant.now(),
            false,
            false
        );
    }
}
