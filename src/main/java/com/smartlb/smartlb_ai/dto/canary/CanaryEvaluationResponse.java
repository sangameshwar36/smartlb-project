package com.smartlb.smartlb_ai.dto.canary;

import java.time.Instant;

/**
 * Real-time canary health evaluation report and traffic split status.
 */
public record CanaryEvaluationResponse(
    String status, // IDLE, IN_PROGRESS, HEALTHY, DEGRADED, ABORTED, ROLLED_BACK, PROMOTED
    int currentWeight,
    String canaryVersion,
    String stableVersion,
    double baselineErrorRate,
    double canaryErrorRate,
    double errorRateDelta,
    double baselineP99LatencyMs,
    double canaryP99LatencyMs,
    double latencyRegressionPct,
    boolean circuitBreakerTripped,
    boolean healthy,
    String abortReason,
    Instant lastEvaluatedAt
) {}
