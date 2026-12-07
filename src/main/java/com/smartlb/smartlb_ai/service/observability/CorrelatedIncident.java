package com.smartlb.smartlb_ai.service.observability;

import lombok.Builder;

import java.time.Instant;
import java.util.List;

/**
 * High-order correlated operational incident aggregating multiple telemetry anomalies,
 * circuit breaker states, and alerts into an explainable root cause hypothesis.
 */
@Builder
public record CorrelatedIncident(
    String correlationId,
    Long tenantId,
    Long websiteId,
    String websiteDomain,
    String severity, // CRITICAL, HIGH, MEDIUM, LOW
    String title,
    String rootCauseHypothesis,
    List<String> contributingFactors,
    List<String> affectedComponents,
    List<String> recommendedActions,
    Instant firstObserved,
    Instant lastObserved,
    int correlatedAlertCount,
    String state // ACTIVE, INVESTIGATING, MITIGATED
) {}

