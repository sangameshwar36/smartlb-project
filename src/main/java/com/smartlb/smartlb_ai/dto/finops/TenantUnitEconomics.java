package com.smartlb.smartlb_ai.dto.finops;

import java.math.BigDecimal;

public record TenantUnitEconomics(
    Long tenantId,
    String tenantName,
    String tenantSlug,
    String subscriptionPlan,
    BigDecimal monthlyRevenue,
    long totalRequests,
    double bandwidthGb,
    int activeBackendServers,
    BigDecimal allocatedCloudCost,
    BigDecimal grossMargin,
    double grossMarginPercent,
    BigDecimal costPerMillionRequests
) {}
