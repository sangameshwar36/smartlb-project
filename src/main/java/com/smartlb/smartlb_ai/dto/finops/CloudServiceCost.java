package com.smartlb.smartlb_ai.dto.finops;

import java.math.BigDecimal;

public record CloudServiceCost(
    String serviceName,
    BigDecimal amount,
    String currency,
    double percentageOfTotal
) {}
