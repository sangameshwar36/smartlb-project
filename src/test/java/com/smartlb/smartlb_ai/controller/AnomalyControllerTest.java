package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.anomaly.*;
import com.smartlb.smartlb_ai.entity.Incident;
import com.smartlb.smartlb_ai.enums.AnomalyCategory;
import com.smartlb.smartlb_ai.enums.AnomalySeverity;
import com.smartlb.smartlb_ai.enums.CircuitBreakerState;
import com.smartlb.smartlb_ai.enums.IncidentStatus;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.anomaly.AnomalyManagementService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(
    controllers = AnomalyController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {JwtAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class}
    )
)
@DisplayName("AnomalyController REST API Tests")
class AnomalyControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AnomalyManagementService anomalyManagementService;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    @Test
    @WithMockUser
    void getOverview_returnsOverviewMetrics() throws Exception {
        AnomalyOverviewResponse response = new AnomalyOverviewResponse(
            15L, 2L, 4L, 5L, 4L, 1L, "isolation-forest-1.0.0", true
        );

        when(anomalyManagementService.getOverview(1L, 10L)).thenReturn(response);

        mockMvc.perform(get("/api/v1/tenants/1/websites/10/anomalies/overview"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalAnomalies").value(15))
            .andExpect(jsonPath("$.criticalCount").value(2))
            .andExpect(jsonPath("$.openIncidents").value(1))
            .andExpect(jsonPath("$.mlModelVersion").value("isolation-forest-1.0.0"));
    }

    @Test
    @WithMockUser
    void getCircuitBreakers_returnsList() throws Exception {
        CircuitBreakerStatusResponse s1 = new CircuitBreakerStatusResponse(
            101L, "srv-1", "10.0.0.1", 8080, CircuitBreakerState.CLOSED, 3
        );
        CircuitBreakerStatusResponse s2 = new CircuitBreakerStatusResponse(
            102L, "srv-2", "10.0.0.2", 8080, CircuitBreakerState.OPEN, 0
        );

        when(anomalyManagementService.getCircuitBreakers(1L, 10L)).thenReturn(List.of(s1, s2));

        mockMvc.perform(get("/api/v1/tenants/1/websites/10/circuit-breakers"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].state").value("CLOSED"))
            .andExpect(jsonPath("$[1].state").value("OPEN"));
    }

    @Test
    @WithMockUser
    void resetCircuitBreaker_invokesService() throws Exception {
        mockMvc.perform(post("/api/v1/tenants/1/websites/10/circuit-breakers/102/reset")
                .with(SecurityMockMvcRequestPostProcessors.csrf()))
            .andExpect(status().isNoContent());

        verify(anomalyManagementService).resetCircuitBreaker(1L, 10L, 102L);
    }

    @Test
    @WithMockUser
    void acknowledgeIncident_updatesStatus() throws Exception {
        Incident inc = Incident.builder()
            .id(55L)
            .tenantId(1L)
            .websiteId(10L)
            .backendId(101L)
            .category(AnomalyCategory.BACKEND_PERFORMANCE)
            .severity(AnomalySeverity.HIGH)
            .status(IncidentStatus.ACKNOWLEDGED)
            .title("High latency spike")
            .description("Latency observed at 800ms")
            .acknowledgedBy("user1")
            .acknowledgedAt(Instant.now())
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .build();
        IncidentResponse response = IncidentResponse.fromEntity(inc);

        when(anomalyManagementService.acknowledgeIncident(eq(1L), eq(10L), eq(55L), any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/tenants/1/websites/10/incidents/55/acknowledge")
                .with(SecurityMockMvcRequestPostProcessors.csrf()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ACKNOWLEDGED"));
    }

    @Test
    @WithMockUser
    void resolveIncident_updatesStatus() throws Exception {
        ResolveIncidentRequest request = new ResolveIncidentRequest("Resolved by operator", "Resolved by operator");
        Incident inc = Incident.builder()
            .id(55L)
            .tenantId(1L)
            .websiteId(10L)
            .backendId(101L)
            .category(AnomalyCategory.BACKEND_PERFORMANCE)
            .severity(AnomalySeverity.HIGH)
            .status(IncidentStatus.RESOLVED)
            .title("High latency spike")
            .description("Latency observed at 800ms")
            .acknowledgedBy("user1")
            .acknowledgedAt(Instant.now())
            .resolvedBy("operator")
            .resolvedAt(Instant.now())
            .resolutionNotes("Resolved by operator")
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .build();
        IncidentResponse response = IncidentResponse.fromEntity(inc);

        when(anomalyManagementService.resolveIncident(eq(1L), eq(10L), eq(55L), any(), any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/tenants/1/websites/10/incidents/55/resolve")
                .with(SecurityMockMvcRequestPostProcessors.csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("RESOLVED"));
    }
}
