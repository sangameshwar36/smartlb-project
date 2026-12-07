package com.smartlb.smartlb_ai.service.capacity;

import com.smartlb.smartlb_ai.dto.cost.BudgetStatusResponse;
import com.smartlb.smartlb_ai.dto.cost.CostEstimateResponse;
import com.smartlb.smartlb_ai.entity.AlertRecord;
import com.smartlb.smartlb_ai.entity.InfrastructureBudget;
import com.smartlb.smartlb_ai.enums.AlertSeverity;
import com.smartlb.smartlb_ai.enums.AlertStatus;
import com.smartlb.smartlb_ai.enums.AlertType;
import com.smartlb.smartlb_ai.enums.BudgetScope;
import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.repository.InfrastructureBudgetRepository;
import com.smartlb.smartlb_ai.service.observability.NotificationDispatcherService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Service managing infrastructure cost budgets, threshold alarms, and forecasted overrun alerts.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BudgetManagementService {

    private final InfrastructureBudgetRepository budgetRepository;
    private final CloudCostEstimationService costEstimationService;

    @Autowired(required = false)
    private NotificationDispatcherService notificationDispatcher;

    /**
     * Creates or updates an infrastructure budget.
     */
    @Transactional
    public InfrastructureBudget saveBudget(
        Long tenantId,
        String name,
        BudgetScope scope,
        String scopeTargetId,
        BigDecimal monthlyLimit,
        BigDecimal alertThresholdPercent,
        String notificationChannel
    ) {
        InfrastructureBudget budget = InfrastructureBudget.builder()
            .tenantId(tenantId)
            .name(name)
            .scope(scope != null ? scope : BudgetScope.TENANT_TOTAL)
            .scopeTargetId(scopeTargetId)
            .monthlyBudgetLimit(monthlyLimit.setScale(2, RoundingMode.HALF_UP))
            .alertThresholdPercent(alertThresholdPercent != null ? alertThresholdPercent : new BigDecimal("80.00"))
            .notificationChannel(notificationChannel != null ? notificationChannel : "EMAIL")
            .currentSpend(BigDecimal.ZERO)
            .forecastedSpend(BigDecimal.ZERO)
            .currency("USD")
            .alertActive(false)
            .build();

        return budgetRepository.save(budget);
    }

    /**
     * Evaluates current and projected spending against configured budgets.
     */
    @Transactional
    public List<BudgetStatusResponse> evaluateBudgets(Long tenantId) {
        List<InfrastructureBudget> budgets = tenantId != null
            ? budgetRepository.findByTenantId(tenantId)
            : budgetRepository.findAll();

        List<BudgetStatusResponse> results = new ArrayList<>();
        int dayOfMonth = LocalDate.now().getDayOfMonth();
        int daysInMonth = LocalDate.now().lengthOfMonth();

        for (InfrastructureBudget b : budgets) {
            CostEstimateResponse costEst = costEstimationService.estimateCost(b.getTenantId(), CloudProvider.SELF_HOSTED, "us-east-1");
            BigDecimal fullMonthCost = costEst.estimatedMonthlyCost();

            // Calculate current spend proportional to elapsed days
            BigDecimal elapsedRatio = BigDecimal.valueOf(dayOfMonth).divide(BigDecimal.valueOf(daysInMonth), 4, RoundingMode.HALF_UP);
            BigDecimal currentSpend = fullMonthCost.multiply(elapsedRatio).setScale(2, RoundingMode.HALF_UP);
            BigDecimal forecastedSpend = fullMonthCost;

            b.setCurrentSpend(currentSpend);
            b.setForecastedSpend(forecastedSpend);

            double consumptionPct = b.getMonthlyBudgetLimit().compareTo(BigDecimal.ZERO) > 0
                ? currentSpend.divide(b.getMonthlyBudgetLimit(), 4, RoundingMode.HALF_UP).doubleValue() * 100.0
                : 0.0;
            consumptionPct = Math.round(consumptionPct * 10.0) / 10.0;

            String status = "HEALTHY";
            boolean shouldAlert = false;

            if (currentSpend.compareTo(b.getMonthlyBudgetLimit()) >= 0) {
                status = "BREACHED";
                shouldAlert = true;
            } else if (BigDecimal.valueOf(consumptionPct).compareTo(b.getAlertThresholdPercent()) >= 0
                || forecastedSpend.compareTo(b.getMonthlyBudgetLimit()) > 0) {
                status = "AT_RISK";
                shouldAlert = true;
            }

            if (shouldAlert && (!b.getAlertActive() || b.getLastAlertSentAt() == null)) {
                b.setAlertActive(true);
                b.setLastAlertSentAt(Instant.now());
                dispatchBudgetAlert(b, currentSpend, forecastedSpend, status);
            } else if (!shouldAlert) {
                b.setAlertActive(false);
            }

            budgetRepository.save(b);

            results.add(BudgetStatusResponse.builder()
                .budgetId(b.getId())
                .tenantId(b.getTenantId())
                .name(b.getName())
                .scope(b.getScope())
                .scopeTargetId(b.getScopeTargetId())
                .monthlyLimit(b.getMonthlyBudgetLimit())
                .currentSpend(currentSpend)
                .forecastedSpend(forecastedSpend)
                .consumptionPercent(consumptionPct)
                .alertThresholdPercent(b.getAlertThresholdPercent())
                .alertActive(b.getAlertActive())
                .status(status)
                .currency(b.getCurrency())
                .lastAlertSentAt(b.getLastAlertSentAt())
                .build());
        }

        return results;
    }

    private void dispatchBudgetAlert(InfrastructureBudget budget, BigDecimal currentSpend, BigDecimal forecastedSpend, String status) {
        log.warn("BUDGET ALERT: Budget '{}' for tenant {} is {}! Current: ${}, Forecasted: ${}, Limit: ${}",
            budget.getName(), budget.getTenantId(), status, currentSpend, forecastedSpend, budget.getMonthlyBudgetLimit());

        if (notificationDispatcher != null) {
            try {
                AlertRecord alert = AlertRecord.builder()
                    .tenantId(budget.getTenantId())
                    .alertType(AlertType.CAPACITY_LIMIT)
                    .severity(status.equals("BREACHED") ? AlertSeverity.CRITICAL : AlertSeverity.WARNING)
                    .status(AlertStatus.OPEN)
                    .message("Infrastructure budget '" + budget.getName() + "' is " + status + ". Current spend: $"
                        + currentSpend + ", Projected: $" + forecastedSpend + ", Limit: $" + budget.getMonthlyBudgetLimit())
                    .deduplicationKey("budget_" + budget.getId() + "_" + status)
                    .build();
                notificationDispatcher.dispatch(budget.getNotificationChannel(), alert, "tenant-" + budget.getTenantId() + "@alerts.smartlb.ai");
            } catch (Exception ex) {
                log.warn("Failed to dispatch budget alert notification: {}", ex.getMessage());
            }
        }
    }
}
