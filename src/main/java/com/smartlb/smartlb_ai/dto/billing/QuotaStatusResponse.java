package com.smartlb.smartlb_ai.dto.billing;

public record QuotaStatusResponse(
    Long tenantId,
    String planKey,
    String planName,
    int websiteUsage,
    int websiteLimit,
    double websiteUsagePercent,
    boolean websiteLimitExceeded,

    int backendUsage,
    int backendLimit,
    double backendUsagePercent,
    boolean backendLimitExceeded,

    long requestUsage,
    long requestQuota,
    double requestUsagePercent,
    boolean requestQuotaExceeded,

    long bandwidthBytesUsage,
    long bandwidthBytesLimit,
    double bandwidthUsagePercent,

    boolean allowIntelligentRouting,
    boolean allowPredictiveScaling,
    boolean allowAnomalyDetection,
    boolean allowCustomSla,
    boolean allowMultiRegion
) {}

