package com.smartlb.smartlb_ai.dto.billing;

import java.math.BigDecimal;
import java.util.Map;

public record AdminBillingOverviewResponse(
    long totalTenants,
    long activeSubscriptions,
    long trialSubscriptions,
    long suspendedSubscriptions,
    long cancelledSubscriptions,
    BigDecimal monthlyRecurringRevenue,
    BigDecimal totalCollectedRevenue,
    BigDecimal totalOutstandingAmount,
    long unpaidInvoicesCount,
    Map<String, Long> subscriptionsByPlan
) {}

