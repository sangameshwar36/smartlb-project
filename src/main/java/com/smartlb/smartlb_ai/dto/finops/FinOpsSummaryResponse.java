package com.smartlb.smartlb_ai.dto.finops;

import java.math.BigDecimal;
import java.util.List;

public record FinOpsSummaryResponse(
    BigDecimal totalCloudSpend,
    BigDecimal totalSaasMrr,
    BigDecimal netGrossProfit,
    double netGrossMarginPercent,
    String currency,
    String billingPeriod,
    List<CloudServiceCost> serviceBreakdown,
    int activeTenantsCount,
    long totalPlatformRequests,
    double totalPlatformBandwidthGb,
    boolean spendAnomalyDetected,
    String spendAnomalyReason
) {}
