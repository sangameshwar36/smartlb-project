package com.smartlb.smartlb_ai.dto.cost;

import lombok.Builder;

import java.math.BigDecimal;

@Builder
public record CostBreakdownItem(
    String category,
    String resourceName,
    String region,
    double quantity,
    String unit,
    BigDecimal unitRate,
    BigDecimal monthlySubtotal,
    String currency
) {}

