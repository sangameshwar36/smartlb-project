package com.smartlb.smartlb_ai.dto.billing;

import java.time.Instant;

public record UsageSummaryResponse(
    Long tenantId,
    Instant billingPeriodStart,
    Instant billingPeriodEnd,
    long totalRequests,
    long successfulRequests,
    long failedRequests,
    long totalBytesTransferred,
    long aiPredictionRequests,
    long anomalyDetections,
    long reportGenerations,
    int currentWebsites,
    int currentBackends,
    int peakWebsites,
    int peakBackends,
    Instant lastUpdated
) {}

