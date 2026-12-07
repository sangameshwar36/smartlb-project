package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.finops.CloudServiceCost;
import com.smartlb.smartlb_ai.dto.finops.FinOpsForecastResponse;
import com.smartlb.smartlb_ai.dto.finops.FinOpsSummaryResponse;
import com.smartlb.smartlb_ai.dto.finops.RecommendationApplyResult;
import com.smartlb.smartlb_ai.dto.finops.TenantUnitEconomics;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.finops.CloudCostIngestionService;
import com.smartlb.smartlb_ai.service.finops.SpendAnomalyGuardrailService;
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

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = FinOpsController.class,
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
@Import(FinOpsControllerTest.TestSecurityConfig.class)
@DisplayName("FinOpsController REST API Tests")
class FinOpsControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;

    @MockitoBean private CloudCostIngestionService ingestionService;
    @MockitoBean private SpendAnomalyGuardrailService guardrailService;
    @MockitoBean private TenantAccessValidator accessValidator;

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /api/v1/finops/summary allows ADMIN and returns FinOps summary")
    void getSummary_AsAdmin_Returns200() throws Exception {
        FinOpsSummaryResponse mockSummary = new FinOpsSummaryResponse(
            new BigDecimal("300.00"),
            new BigDecimal("500.00"),
            new BigDecimal("200.00"),
            40.0,
            "USD",
            "2026-11",
            List.of(new CloudServiceCost("Compute", new BigDecimal("150.00"), "USD", 50.0)),
            2,
            500000L,
            12.5,
            false,
            null
        );

        when(ingestionService.getFinOpsSummary(anyString())).thenReturn(mockSummary);

        mockMvc.perform(get("/api/v1/finops/summary?period=2026-11"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalCloudSpend").value(300.00))
            .andExpect(jsonPath("$.totalSaasMrr").value(500.00))
            .andExpect(jsonPath("$.netGrossProfit").value(200.00))
            .andExpect(jsonPath("$.netGrossMarginPercent").value(40.0));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("GET /api/v1/finops/summary denies CUSTOMER with 403 Forbidden")
    void getSummary_AsCustomer_Returns403() throws Exception {
        mockMvc.perform(get("/api/v1/finops/summary"))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /api/v1/finops/tenants allows ADMIN to view all tenant unit economics")
    void getTenantEconomics_AsAdmin_Returns200() throws Exception {
        when(accessValidator.isGlobalAdmin()).thenReturn(true);
        when(ingestionService.getTenantUnitEconomics(anyString(), eq(null))).thenReturn(List.of(
            new TenantUnitEconomics(
                1L, "Acme", "acme", "Enterprise", new BigDecimal("499.00"),
                1000000L, 5.0, 2, new BigDecimal("120.00"),
                new BigDecimal("379.00"), 76.0, new BigDecimal("120.00")
            )
        ));

        mockMvc.perform(get("/api/v1/finops/tenants?period=2026-11"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].tenantSlug").value("acme"))
            .andExpect(jsonPath("$[0].monthlyRevenue").value(499.00))
            .andExpect(jsonPath("$[0].grossMarginPercent").value(76.0));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("GET /api/v1/finops/tenants rejects non-ADMIN viewing cross-tenant list")
    void getTenantEconomics_AsCustomer_CrossTenant_Throws403() throws Exception {
        when(accessValidator.isGlobalAdmin()).thenReturn(false);

        mockMvc.perform(get("/api/v1/finops/tenants"))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /api/v1/finops/forecast returns predictive month-end cloud spend")
    void getForecast_AsAdmin_Returns200() throws Exception {
        FinOpsForecastResponse mockForecast = new FinOpsForecastResponse(
            new BigDecimal("350.00"),
            new BigDecimal("550.00"),
            new BigDecimal("200.00"),
            36.4,
            0.92,
            List.of()
        );

        when(ingestionService.getForecast(anyString())).thenReturn(mockForecast);

        mockMvc.perform(get("/api/v1/finops/forecast?period=2026-11"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.projectedMonthEndSpend").value(350.00))
            .andExpect(jsonPath("$.confidenceLevel").value(0.92));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /api/v1/finops/recommendations/{uuid}/apply enforces dryRun=true by default")
    void applyRecommendation_DefaultDryRun_Returns200() throws Exception {
        RecommendationApplyResult mockResult = new RecommendationApplyResult(
            "rec_idle_501", true, "DRY_RUN_PREVIEW", new BigDecimal("18.50"),
            "Dry-run preview: verified target resource", "backend-server-501"
        );

        when(guardrailService.applyRecommendation(eq("rec_idle_501"), eq(true), anyLong()))
            .thenReturn(mockResult);

        mockMvc.perform(post("/api/v1/finops/recommendations/rec_idle_501/apply"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.dryRun").value(true))
            .andExpect(jsonPath("$.status").value("DRY_RUN_PREVIEW"))
            .andExpect(jsonPath("$.estimatedMonthlySavings").value(18.50));
    }
}
