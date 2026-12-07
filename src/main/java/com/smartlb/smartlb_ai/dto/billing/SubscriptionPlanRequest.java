package com.smartlb.smartlb_ai.dto.billing;

import com.smartlb.smartlb_ai.enums.PlanTier;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record SubscriptionPlanRequest(
    @NotBlank(message = "Plan key is required")
    @Size(max = 50)
    String planKey,

    @NotBlank(message = "Plan name is required")
    @Size(max = 100)
    String name,

    @Size(max = 500)
    String description,

    @NotNull(message = "Plan tier is required")
    PlanTier tier,

    @NotNull(message = "Monthly price is required")
    @DecimalMin(value = "0.0", inclusive = true)
    BigDecimal priceMonthly,

    @NotBlank
    String currency,

    int maxWebsites,
    int maxBackendsPerWebsite,
    long monthlyRequestQuota,
    long maxBandwidthBytes,

    @NotNull
    BigDecimal overagePricePerThousandRequests,

    boolean allowIntelligentRouting,
    boolean allowPredictiveScaling,
    boolean allowAnomalyDetection,
    boolean allowCustomSla,
    boolean allowMultiRegion,
    boolean prioritySupport,
    boolean isActive
) {}

