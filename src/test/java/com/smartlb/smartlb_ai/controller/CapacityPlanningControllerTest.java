package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.capacity.CapacityForecastResponse;
import com.smartlb.smartlb_ai.dto.capacity.InfrastructureOverviewResponse;
import com.smartlb.smartlb_ai.enums.ForecastHorizon;
import com.smartlb.smartlb_ai.enums.OverloadRisk;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.capacity.CapacityPlanningEngine;
import com.smartlb.smartlb_ai.service.capacity.CapacitySimulationEngine;
import com.smartlb.smartlb_ai.service.capacity.InfrastructureInventoryService;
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

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = CapacityPlanningController.class,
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
@Import(CapacityPlanningControllerTest.TestSecurityConfig.class)
@DisplayName("CapacityPlanningController REST API Tests")
class CapacityPlanningControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;

    @MockitoBean private InfrastructureInventoryService inventoryService;
    @MockitoBean private CapacityPlanningEngine planningEngine;
    @MockitoBean private CapacitySimulationEngine simulationEngine;
    @MockitoBean private TenantAccessValidator accessValidator;

    @Test
    @WithMockUser(roles = "TENANT_ADMIN")
    @DisplayName("GET /api/v1/capacity/inventory/overview returns infrastructure overview")
    void getInventoryOverview_Success() throws Exception {
        when(accessValidator.resolveTenantId(1L)).thenReturn(1L);

        InfrastructureOverviewResponse overview = InfrastructureOverviewResponse.builder()
            .totalRegisteredResources(5)
            .activeResources(4)
            .staleTelemetryResources(1)
            .allocatedCpuCores(10.0)
            .allocatedMemoryMb(20480L)
            .allocatedStorageGb(500L)
            .averageObservedCpuPercent(32.0)
            .averageObservedMemoryPercent(40.0)
            .resourcesByRegion(Map.of("us-east-1", 5L))
            .resourcesByProvider(Map.of("AWS", 5L))
            .resourcesByType(Map.of("BACKEND_CONTAINER", 5L))
            .staleTelemetryWarnings(List.of())
            .build();
        when(inventoryService.getOverview(1L)).thenReturn(overview);

        mockMvc.perform(get("/api/v1/capacity/inventory/overview")
                .param("tenantId", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalRegisteredResources").value(5))
            .andExpect(jsonPath("$.activeResources").value(4))
            .andExpect(jsonPath("$.averageObservedCpuPercent").value(32.0));
    }

    @Test
    @WithMockUser(roles = "TENANT_ADMIN")
    @DisplayName("GET /api/v1/capacity/forecast returns capacity forecast")
    void getForecast_Success() throws Exception {
        when(accessValidator.resolveTenantId(null)).thenReturn(1L);

        CapacityForecastResponse forecast = CapacityForecastResponse.builder()
            .websiteId(100L)
            .websiteDomain("api.example.com")
            .horizon(ForecastHorizon.ONE_HOUR)
            .windowStart(Instant.now())
            .windowEnd(Instant.now().plusSeconds(3600))
            .expectedDemandRps(50.0)
            .peakDemandRps(95.0)
            .predictedRequests(180000L)
            .currentHealthyInstances(3)
            .requiredInstances(3)
            .measuredAvailableCapacityRps(150.0)
            .capacityHeadroomPercent(36.67)
            .overloadRisk(OverloadRisk.LOW)
            .confidence("HIGH")
            .expectedComputeCores(6.0)
            .expectedMemoryMb(6144L)
            .shortageWarning(false)
            .analysisNotes(List.of())
            .build();
        when(planningEngine.forecastCapacity(100L, ForecastHorizon.ONE_HOUR)).thenReturn(forecast);

        mockMvc.perform(get("/api/v1/capacity/forecast")
                .param("websiteId", "100")
                .param("horizon", "ONE_HOUR"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.websiteId").value(100))
            .andExpect(jsonPath("$.websiteDomain").value("api.example.com"))
            .andExpect(jsonPath("$.overloadRisk").value("LOW"));
    }
}
