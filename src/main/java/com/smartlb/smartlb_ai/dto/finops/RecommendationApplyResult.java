package com.smartlb.smartlb_ai.dto.finops;

import java.math.BigDecimal;

public record RecommendationApplyResult(
    String recommendationUuid,
    boolean dryRun,
    String status,
    BigDecimal estimatedMonthlySavings,
    String message,
    String affectedResource
) {}
