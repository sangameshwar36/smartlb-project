package com.smartlb.smartlb_ai.dto.developer;

import java.util.Map;

public record DeveloperAnalyticsResponse(
    long totalRequests,
    long successfulRequests,
    long failedRequests,
    long rateLimitViolations,
    double averageLatencyMs,
    Map<String, Long> requestsByEndpoint,
    Map<String, Long> requestsByStatusCode,
    long webhookSuccessCount,
    long webhookFailureCount
) {}

