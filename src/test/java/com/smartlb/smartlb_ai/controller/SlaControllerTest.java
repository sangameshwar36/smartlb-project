package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.sla.CreateSlaRequest;
import com.smartlb.smartlb_ai.dto.sla.SlaComplianceResponse;
import com.smartlb.smartlb_ai.dto.sla.SlaResponse;
import com.smartlb.smartlb_ai.enums.SlaStatus;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.sla.SlaEvaluationService;
import com.smartlb.smartlb_ai.service.sla.SlaManagementService;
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
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = SlaController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {JwtAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class}
    )
)
@DisplayName("SlaController REST API Tests")
class SlaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private SlaManagementService slaManagementService;

    @MockitoBean
    private SlaEvaluationService slaEvaluationService;

    @MockitoBean
    private TenantAccessValidator tenantAccessValidator;

    @Test
    @WithMockUser
    @DisplayName("POST /api/v1/sla creates SLA and returns 201 Created")
    void testCreateSla() throws Exception {
        when(tenantAccessValidator.resolveTenantId(any())).thenReturn(1L);

        CreateSlaRequest req = CreateSlaRequest.builder()
            .name("Default Website SLA")
            .description("99.9% uptime and sub-200ms latency")
            .targetAvailabilityPct(99.9)
            .maxLatencyMs(200L)
            .targetLatencyPct(95.0)
            .maxErrorRatePct(1.0)
            .measurementWindowHours(24)
            .build();

        SlaResponse resp = SlaResponse.builder()
            .id(10L)
            .tenantId(1L)
            .name("Default Website SLA")
            .targetAvailabilityPct(99.9)
            .maxLatencyMs(200L)
            .targetLatencyPct(95.0)
            .maxErrorRatePct(1.0)
            .measurementWindowHours(24)
            .enabled(true)
            .currentStatus(SlaStatus.COMPLIANT)
            .build();

        when(slaManagementService.createSla(eq(1L), any(CreateSlaRequest.class))).thenReturn(resp);

        mockMvc.perform(post("/api/v1/sla")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(10))
            .andExpect(jsonPath("$.name").value("Default Website SLA"))
            .andExpect(jsonPath("$.targetAvailabilityPct").value(99.9))
            .andExpect(jsonPath("$.currentStatus").value("COMPLIANT"));
    }

    @Test
    @WithMockUser
    @DisplayName("GET /api/v1/sla/{id}/compliance returns 200 with evaluation breakdown")
    void testGetSlaCompliance() throws Exception {
        when(tenantAccessValidator.resolveTenantId(any())).thenReturn(1L);

        SlaComplianceResponse compliance = SlaComplianceResponse.builder()
            .slaConfigId(10L)
            .tenantId(1L)
            .slaName("Production SLA")
            .status(SlaStatus.COMPLIANT)
            .targetAvailabilityPct(99.9)
            .actualAvailabilityPct(99.98)
            .remainingErrorBudgetPct(80.0)
            .actualP95LatencyMs(85.0)
            .actualErrorRatePct(0.2)
            .totalRequests(5000L)
            .recentViolations(Collections.emptyList())
            .build();

        when(slaManagementService.getSlaCompliance(1L, 10L)).thenReturn(compliance);

        mockMvc.perform(get("/api/v1/sla/10/compliance"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.slaConfigId").value(10))
            .andExpect(jsonPath("$.status").value("COMPLIANT"))
            .andExpect(jsonPath("$.actualAvailabilityPct").value(99.98))
            .andExpect(jsonPath("$.remainingErrorBudgetPct").value(80.0));
    }

    @Test
    @WithMockUser
    @DisplayName("DELETE /api/v1/sla/{id} returns 204 No Content")
    void testDeleteSla() throws Exception {
        when(tenantAccessValidator.resolveTenantId(any())).thenReturn(1L);
        doNothing().when(slaManagementService).deleteSla(1L, 10L);

        mockMvc.perform(delete("/api/v1/sla/10").with(csrf()))
            .andExpect(status().isNoContent());
    }
}
