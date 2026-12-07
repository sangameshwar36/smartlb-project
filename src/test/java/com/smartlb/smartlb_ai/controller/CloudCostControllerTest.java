package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.cost.CostEstimateResponse;
import com.smartlb.smartlb_ai.dto.cost.TenantCostAllocationResponse;
import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.enums.CostAllocationMethod;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.capacity.BudgetManagementService;
import com.smartlb.smartlb_ai.service.capacity.CloudCostEstimationService;
import com.smartlb.smartlb_ai.service.capacity.CostOptimizationRecommendationService;
import com.smartlb.smartlb_ai.service.capacity.TenantCostAllocationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = CloudCostController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {
            JwtAuthenticationFilter.class,
            JwtTokenProvider.class,
            JwtAuthenticationEntryPoint.class,
            ApiKeyAuthenticationFilter.class
        }
    )
)
@Import(CloudCostControllerTest.TestSecurityConfig.class)
@DisplayName("CloudCostController REST API Tests")
class CloudCostControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;

    @MockitoBean private CloudCostEstimationService costEstimationService;
    @MockitoBean private TenantCostAllocationService tenantCostAllocationService;
    @MockitoBean private CostOptimizationRecommendationService recommendationService;
    @MockitoBean private BudgetManagementService budgetManagementService;
    @MockitoBean private TenantAccessValidator accessValidator;

    @Test
    @WithMockUser(roles = "TENANT_ADMIN")
    @DisplayName("GET /api/v1/cost/estimate returns multi-cloud cost estimate")
    void getCostEstimate_Success() throws Exception {
        when(accessValidator.resolveTenantId(1L)).thenReturn(1L);

        CostEstimateResponse estimate = CostEstimateResponse.builder()
            .provider(CloudProvider.AWS)
            .region("us-east-1")
            .currency("USD")
            .estimatedHourlyCost(new BigDecimal("0.17"))
            .estimatedDailyCost(new BigDecimal("4.15"))
            .estimatedMonthlyCost(new BigDecimal("124.50"))
            .estimatedCostPerMillionRequests(new BigDecimal("1.25"))
            .costByCategory(Map.of("COMPUTE", new BigDecimal("100.00"), "LOAD_BALANCING", new BigDecimal("24.50")))
            .items(List.of())
            .usesLivePricing(false)
            .pricingNote("Test estimate")
            .build();
        when(costEstimationService.estimateCost(1L, CloudProvider.AWS, "us-east-1")).thenReturn(estimate);

        mockMvc.perform(get("/api/v1/cost/estimate")
                .param("tenantId", "1")
                .param("provider", "AWS")
                .param("region", "us-east-1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.provider").value("AWS"))
            .andExpect(jsonPath("$.currency").value("USD"))
            .andExpect(jsonPath("$.estimatedMonthlyCost").value(124.50));
    }

    @Test
    @WithMockUser(roles = "TENANT_ADMIN")
    @DisplayName("GET /api/v1/cost/allocation returns tenant cost allocation and margin")
    void getCostAllocation_Success() throws Exception {
        when(accessValidator.resolveTenantId(1L)).thenReturn(1L);

        TenantCostAllocationResponse allocation = TenantCostAllocationResponse.builder()
            .tenantId(1L)
            .tenantSlug("tenant-1")
            .allocationMethod(CostAllocationMethod.MEASURED_UTILIZATION)
            .billingPeriod("2026-11")
            .currency("USD")
            .directInfrastructureCost(new BigDecimal("60.00"))
            .sharedInfrastructureCost(new BigDecimal("15.00"))
            .allocatedTotalCost(new BigDecimal("75.00"))
            .estimatedCustomerCharge(new BigDecimal("199.00"))
            .estimatedGrossMargin(new BigDecimal("124.00"))
            .estimatedGrossMarginPercent(62.3)
            .costByWebsite(Map.of("app.example.com", new BigDecimal("60.00")))
            .costByRegion(Map.of("us-east-1", new BigDecimal("75.00")))
            .costByCategory(Map.of("COMPUTE", new BigDecimal("60.00")))
            .lineItems(List.of())
            .build();

        when(tenantCostAllocationService.calculateTenantAllocation(1L, CostAllocationMethod.MEASURED_UTILIZATION, CloudProvider.AWS))
            .thenReturn(allocation);

        mockMvc.perform(get("/api/v1/cost/allocation")
                .param("tenantId", "1")
                .param("provider", "AWS")
                .param("method", "MEASURED_UTILIZATION"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tenantId").value(1))
            .andExpect(jsonPath("$.directInfrastructureCost").value(60.00))
            .andExpect(jsonPath("$.estimatedGrossMargin").value(124.00))
            .andExpect(jsonPath("$.estimatedGrossMarginPercent").value(62.3));
    }
}
