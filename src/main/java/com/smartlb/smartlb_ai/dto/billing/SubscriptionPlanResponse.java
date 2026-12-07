package com.smartlb.smartlb_ai.dto.billing;

import com.smartlb.smartlb_ai.enums.PlanTier;

import java.math.BigDecimal;
import java.time.Instant;

public record SubscriptionPlanResponse(
    Long id,
    String planKey,
    String name,
    String description,
    PlanTier tier,
    BigDecimal priceMonthly,
    String currency,
    int maxWebsites,
    int maxBackendsPerWebsite,
    long monthlyRequestQuota,
    long maxBandwidthBytes,
    BigDecimal overagePricePerThousandRequests,
    boolean allowIntelligentRouting,
    boolean allowPredictiveScaling,
    boolean allowAnomalyDetection,
    boolean allowCustomSla,
    boolean allowMultiRegion,
    boolean prioritySupport,
    boolean isActive,
    Instant createdAt,
    Instant updatedAt
) {}

