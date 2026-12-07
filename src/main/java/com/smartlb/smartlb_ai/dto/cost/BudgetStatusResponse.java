package com.smartlb.smartlb_ai.dto.cost;

import com.smartlb.smartlb_ai.enums.BudgetScope;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;

@Builder
public record BudgetStatusResponse(
    Long budgetId,
    Long tenantId,
    String name,
    BudgetScope scope,
    String scopeTargetId,
    BigDecimal monthlyLimit,
    BigDecimal currentSpend,
    BigDecimal forecastedSpend,
    double consumptionPercent,
    BigDecimal alertThresholdPercent,
    boolean alertActive,
    String status, // HEALTHY, AT_RISK, BREACHED
    String currency,
    Instant lastAlertSentAt
) {}

