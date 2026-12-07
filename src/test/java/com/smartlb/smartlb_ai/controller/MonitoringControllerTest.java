package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.monitoring.MonitoringOverviewResponse;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.telemetry.MonitoringService;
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
import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = MonitoringController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {JwtAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class}
    )
)
@DisplayName("MonitoringController Security and Contract Tests")
class MonitoringControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MonitoringService monitoringService;

    @Test
    @WithMockUser
    @DisplayName("GET /overview returns 200 with tenant overview metrics")
    void getOverview_returns200() throws Exception {
        MonitoringOverviewResponse response = MonitoringOverviewResponse.builder()
            .tenantId(1L)
            .totalRequests(500)
            .successfulRequests(480)
            .error4xxCount(15)
            .error5xxCount(5)
            .successPercentage(96.0)
            .errorRatePercentage(4.0)
            .requestsPerSec(12.5)
            .avgLatencyMs(35.2)
            .p50LatencyMs(25.0)
            .p95LatencyMs(65.0)
            .p99LatencyMs(95.0)
            .totalWebsites(2)
            .totalServers(4)
            .healthyServers(3)
            .unhealthyServers(1)
            .unknownServers(0)
            .queryWindowStart(Instant.now().minusSeconds(3600))
            .queryWindowEnd(Instant.now())
            .build();

        when(monitoringService.getTenantOverview(eq(1L), eq(60))).thenReturn(response);

        mockMvc.perform(get("/api/v1/tenants/1/monitoring/overview?minutesBack=60")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tenantId").value(1L))
            .andExpect(jsonPath("$.totalRequests").value(500))
            .andExpect(jsonPath("$.successPercentage").value(96.0))
            .andExpect(jsonPath("$.healthyServers").value(3));
    }

    @Test
    @WithMockUser
    @DisplayName("GET /timeseries returns 200 with timeseries data list")
    void getTimeseries_returns200() throws Exception {
        when(monitoringService.getTimeseries(eq(1L), eq(null), eq(60))).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/tenants/1/monitoring/timeseries?minutesBack=60")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk());
    }
}
