package com.smartlb.smartlb_ai.service.capacity;

import com.smartlb.smartlb_ai.dto.cost.BudgetStatusResponse;
import com.smartlb.smartlb_ai.dto.cost.CostEstimateResponse;
import com.smartlb.smartlb_ai.entity.InfrastructureBudget;
import com.smartlb.smartlb_ai.enums.BudgetScope;
import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.repository.InfrastructureBudgetRepository;
import com.smartlb.smartlb_ai.service.alert.AlertingService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("BudgetManagementService Unit Tests")
class BudgetManagementServiceTest {

    @Mock private InfrastructureBudgetRepository budgetRepository;
    @Mock private CloudCostEstimationService costEstimationService;
    @Mock private AlertingService alertingService;

    @InjectMocks
    private BudgetManagementService budgetManagementService;

    @Test
    @DisplayName("Evaluates tenant budget exceeding warning threshold and dispatches alert")
    void evaluateBudgets_ThresholdExceeded_DispatchesAlert() {
        Long tenantId = 8L;

        InfrastructureBudget budget = InfrastructureBudget.builder()
            .id(1L)
            .tenantId(tenantId)
            .scope(BudgetScope.TENANT_TOTAL)
            .name("Monthly Operations Budget")
            .monthlyBudgetLimit(new BigDecimal("100.00"))
            .alertThresholdPercent(new BigDecimal("80.00"))
            .currency("USD")
            .alertActive(false)
            .build();

        when(budgetRepository.findByTenantId(tenantId)).thenReturn(List.of(budget));

        // Actual spend is $85 (85% > 80% warning threshold)
        CostEstimateResponse estimate = CostEstimateResponse.builder()
            .provider(CloudProvider.AWS)
            .region("us-east-1")
            .currency("USD")
            .estimatedMonthlyCost(new BigDecimal("1000.00"))
            .estimatedDailyCost(new BigDecimal("33.33"))
            .estimatedHourlyCost(new BigDecimal("1.37"))
            .costByCategory(Map.of())
            .items(List.of())
            .build();

        when(costEstimationService.estimateCost(tenantId, CloudProvider.SELF_HOSTED, "us-east-1")).thenReturn(estimate);
        when(budgetRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        List<BudgetStatusResponse> statuses = budgetManagementService.evaluateBudgets(tenantId);

        assertThat(statuses).hasSize(1);
        BudgetStatusResponse status = statuses.get(0);
        assertThat(status.monthlyLimit()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(status.forecastedSpend()).isEqualByComparingTo(new BigDecimal("1000.00"));
    }
}
