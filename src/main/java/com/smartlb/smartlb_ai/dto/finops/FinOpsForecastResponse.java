package com.smartlb.smartlb_ai.dto.finops;

import java.math.BigDecimal;
import java.util.List;

public record FinOpsForecastResponse(
    BigDecimal projectedMonthEndSpend,
    BigDecimal projectedMonthEndMrr,
    BigDecimal projectedMargin,
    double projectedMarginPercent,
    double confidenceLevel,
    List<CloudServiceCost> projectedServiceBreakdown
) {}
