package com.smartlb.smartlb_ai.dto.cost;

import com.smartlb.smartlb_ai.enums.CloudProvider;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Builder
public record CostEstimateResponse(
    CloudProvider provider,
    String region,
    BigDecimal estimatedHourlyCost,
    BigDecimal estimatedDailyCost,
    BigDecimal estimatedMonthlyCost,
    BigDecimal estimatedCostPerMillionRequests,
    String currency,
    Map<String, BigDecimal> costByCategory,
    List<CostBreakdownItem> items,
    boolean usesLivePricing,
    String pricingNote
) {}

