package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.analytics.AdminPlatformOverviewResponse;
import com.smartlb.smartlb_ai.dto.analytics.AdminTenantSummaryResponse;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.analytics.AdminAnalyticsService;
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

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = AdminAnalyticsController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {JwtAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class}
    )
)
@Import(AdminAnalyticsControllerTest.TestSecurityConfig.class)
@DisplayName("AdminAnalyticsController Security & Authorization Tests")
class AdminAnalyticsControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminAnalyticsService adminAnalyticsService;

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /api/v1/admin/analytics/overview allows ADMIN access and returns 200")
    void testGetPlatformOverviewAdmin() throws Exception {
        AdminPlatformOverviewResponse resp = AdminPlatformOverviewResponse.builder()
            .totalTenants(5)
            .activeTenants(5)
            .totalWebsites(12)
            .totalBackends(24)
            .healthyBackends(23)
            .unhealthyBackends(1)
            .totalRequests(100000L)
            .requestsPerSec(115.7)
            .platformErrorRatePct(0.35)
            .platformAvailabilityPct(99.95)
            .activeIncidents(1)
            .openAlerts(2)
            .systemMetrics(Map.of("jvmUptimeSeconds", 3600))
            .build();

        when(adminAnalyticsService.getPlatformOverview()).thenReturn(resp);

        mockMvc.perform(get("/api/v1/admin/analytics/overview"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalTenants").value(5))
            .andExpect(jsonPath("$.totalWebsites").value(12))
            .andExpect(jsonPath("$.platformAvailabilityPct").value(99.95));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("GET /api/v1/admin/analytics/overview rejects CUSTOMER access with 403 Forbidden")
    void testGetPlatformOverviewCustomerForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/admin/analytics/overview"))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /api/v1/admin/analytics/tenants allows ADMIN access and returns tenant summaries")
    void testGetTenantSummariesAdmin() throws Exception {
        AdminTenantSummaryResponse s1 = AdminTenantSummaryResponse.builder()
            .tenantId(1L)
            .tenantName("Acme Corp")
            .slug("acme")
            .plan("ENTERPRISE")
            .websiteCount(3)
            .backendCount(6)
            .totalRequests(50000L)
            .requestsPerSec(58.0)
            .errorRatePct(0.1)
            .avgLatencyMs(35.0)
            .availabilityPct(99.98)
            .operationalStatus("HEALTHY")
            .slaStatus("COMPLIANT")
            .build();

        when(adminAnalyticsService.getTenantSummaries()).thenReturn(List.of(s1));

        mockMvc.perform(get("/api/v1/admin/analytics/tenants"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].tenantId").value(1))
            .andExpect(jsonPath("$[0].slug").value("acme"))
            .andExpect(jsonPath("$[0].slaStatus").value("COMPLIANT"));
    }
}

