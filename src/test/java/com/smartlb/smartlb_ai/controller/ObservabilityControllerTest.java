package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.observability.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = ObservabilityController.class,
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
@Import(ObservabilityControllerTest.TestSecurityConfig.class)
@DisplayName("ObservabilityController REST API Tests")
class ObservabilityControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;

    @MockitoBean private OperationalDiagnosticService diagnosticService;
    @MockitoBean private TraceRepositoryService traceRepositoryService;
    @MockitoBean private StructuredLogService structuredLogService;
    @MockitoBean private SloEngineService sloEngineService;
    @MockitoBean private IncidentCorrelationEngine correlationEngine;
    @MockitoBean private ServiceCatalogService serviceCatalogService;
    @MockitoBean private SreGameDaySimulationService gameDaySimulationService;
    @MockitoBean private TenantAccessValidator accessValidator;

    @Test
    @WithMockUser(username = "admin@smartlb.ai", roles = "ADMIN")
    @DisplayName("GET /api/v1/observability/overview returns global SRE overview")
    void testGetOverview() throws Exception {
        Map<String, Object> overview = Map.of(
            "healthyBackends", 10,
            "unhealthyBackends", 1,
            "systemStatus", "HEALTHY"
        );
        when(diagnosticService.getGlobalOperationalOverview(any())).thenReturn(overview);

        mockMvc.perform(get("/api/v1/observability/overview"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.healthyBackends").value(10))
            .andExpect(jsonPath("$.systemStatus").value("HEALTHY"));
    }

    @Test
    @WithMockUser(username = "admin@smartlb.ai", roles = "ADMIN")
    @DisplayName("GET /api/v1/observability/traces/{traceId} returns trace details")
    void testGetTraceById() throws Exception {
        TraceRecord record = TraceRecord.builder()
            .traceId("trace123")
            .tenantId(1L)
            .domain("app.example.com")
            .totalDurationMs(35)
            .statusCode(200)
            .success(true)
            .spans(Collections.emptyList())
            .build();

        when(traceRepositoryService.findByTraceId("trace123")).thenReturn(Optional.of(record));

        mockMvc.perform(get("/api/v1/observability/traces/trace123"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.traceId").value("trace123"))
            .andExpect(jsonPath("$.totalDurationMs").value(35));
    }

    @Test
    @WithMockUser(username = "admin@smartlb.ai", roles = "ADMIN")
    @DisplayName("GET /api/v1/observability/slos returns tenant SLO compliance and error budgets")
    void testGetSlos() throws Exception {
        SloStatusResponse slo = SloStatusResponse.builder()
            .sloId(1L)
            .name("Gateway Availability")
            .sliType("AVAILABILITY")
            .targetValue(99.9)
            .currentValue(99.95)
            .compliant(true)
            .remainingErrorBudgetPct(50.0)
            .burnRate(0.5)
            .status("HEALTHY")
            .build();

        when(sloEngineService.evaluateTenantSlos(eq(1L), eq(24))).thenReturn(List.of(slo));

        mockMvc.perform(get("/api/v1/observability/slos?tenantId=1&windowHours=24"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].name").value("Gateway Availability"))
            .andExpect(jsonPath("$[0].compliant").value(true))
            .andExpect(jsonPath("$[0].remainingErrorBudgetPct").value(50.0));
    }
}

