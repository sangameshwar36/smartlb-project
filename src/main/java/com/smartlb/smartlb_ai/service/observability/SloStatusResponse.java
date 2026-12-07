package com.smartlb.smartlb_ai.service.observability;

import lombok.Builder;

import java.time.Instant;

/**
 * Real-time SLO status, SLI measurement, and error budget calculation response.
 */
@Builder
public record SloStatusResponse(
    Long sloId,
    String name,
    Long tenantId,
    Long websiteId,
    String sliType,
    double targetValue,
    double currentValue,
    boolean compliant,
    long totalEvents,
    long failedEvents,
    double permittedErrorRate,
    double remainingErrorBudgetPct,
    double burnRate,
    String status, // HEALTHY, AT_RISK, BREACHED
    Instant windowStart,
    Instant windowEnd
) {}

