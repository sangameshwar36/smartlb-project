package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.analytics.AnalyticsOverviewResponse;
import com.smartlb.smartlb_ai.dto.analytics.TrafficAnalyticsResponse;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.analytics.OperationalTimelineService;
import com.smartlb.smartlb_ai.service.analytics.PerformanceAnalyticsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(
    controllers = AnalyticsController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {JwtAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class}
    )
)
@DisplayName("AnalyticsController REST API Tests")
class AnalyticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PerformanceAnalyticsService performanceAnalyticsService;

    @MockitoBean
    private OperationalTimelineService operationalTimelineService;

    @MockitoBean
    private TenantAccessValidator tenantAccessValidator;

    @Test
    @WithMockUser
    @DisplayName("GET /api/v1/analytics/overview returns 200 with overview payload")
    void testGetOverview() throws Exception {
        when(tenantAccessValidator.resolveTenantId(any())).thenReturn(1L);

        AnalyticsOverviewResponse mockResp = AnalyticsOverviewResponse.builder()
            .tenantId(1L)
            .totalRequests(1500L)
            .requestsPerSec(25.0)
            .successfulRequests(1450L)
            .failedRequests(50L)
            .successPercentage(96.67)
            .errorRatePercentage(3.33)
            .avgLatencyMs(45.5)
            .p50LatencyMs(35.0)
            .p95LatencyMs(85.0)
            .p99LatencyMs(140.0)
            .availabilityPercentage(99.8)
            .totalDowntimeSeconds(30L)
            .healthyBackends(3)
            .unhealthyBackends(0)
            .totalBackends(3)
            .activeIncidents(0L)
            .openAlerts(1L)
            .activeReplicas(3)
            .build();

        when(performanceAnalyticsService.getOverview(eq(1L), any(), any(), any(), any()))
            .thenReturn(mockResp);

        mockMvc.perform(get("/api/v1/analytics/overview")
                .param("targetTenantId", "1")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tenantId").value(1))
            .andExpect(jsonPath("$.totalRequests").value(1500))
            .andExpect(jsonPath("$.availabilityPercentage").value(99.8))
            .andExpect(jsonPath("$.p95LatencyMs").value(85.0));
    }

    @Test
    @WithMockUser
    @DisplayName("GET /api/v1/analytics/traffic returns 200 with status code distribution")
    void testGetTraffic() throws Exception {
        when(tenantAccessValidator.resolveTenantId(any())).thenReturn(1L);

        TrafficAnalyticsResponse mockTraffic = TrafficAnalyticsResponse.builder()
            .tenantId(1L)
            .totalRequests(2000L)
            .requestsPerSec(33.3)
            .peakRps(55.0)
            .statusCodeDistribution(Map.of("2xx/3xx", 1950L, "4xx", 30L, "5xx", 20L))
            .requestsByWebsite(Map.of("example.com", 2000L))
            .requestsByBackend(Map.of("backend-1", 1000L, "backend-2", 1000L))
            .timeseries(Collections.emptyList())
            .build();

        when(performanceAnalyticsService.getTraffic(eq(1L), any(), any(), any(), any()))
            .thenReturn(mockTraffic);

        mockMvc.perform(get("/api/v1/analytics/traffic")
                .param("targetTenantId", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalRequests").value(2000))
            .andExpect(jsonPath("$.statusCodeDistribution['2xx/3xx']").value(1950))
            .andExpect(jsonPath("$.statusCodeDistribution['5xx']").value(20));
    }
}

