package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.alert.AcknowledgeAlertRequest;
import com.smartlb.smartlb_ai.dto.alert.AlertResponse;
import com.smartlb.smartlb_ai.dto.alert.ResolveAlertRequest;
import com.smartlb.smartlb_ai.enums.AlertSeverity;
import com.smartlb.smartlb_ai.enums.AlertStatus;
import com.smartlb.smartlb_ai.enums.AlertType;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.alert.AlertingService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = AlertController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {JwtAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class}
    )
)
@DisplayName("AlertController REST API Tests")
class AlertControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private AlertingService alertingService;

    @MockitoBean
    private TenantAccessValidator tenantAccessValidator;

    @Test
    @WithMockUser
    @DisplayName("GET /api/v1/alerts returns 200 with paginated alerts")
    void testGetAlerts() throws Exception {
        when(tenantAccessValidator.resolveTenantId(any())).thenReturn(1L);

        AlertResponse alert = AlertResponse.builder()
            .id(101L)
            .tenantId(1L)
            .alertType(AlertType.SLA_BREACH)
            .severity(AlertSeverity.CRITICAL)
            .status(AlertStatus.OPEN)
            .title("SLA Breach Alert")
            .message("P95 latency exceeded objective")
            .deduplicationKey("SLA_BREACH:1:1")
            .createdAt(Instant.now())
            .build();

        when(alertingService.getTenantAlerts(eq(1L), any(), any(), any()))
            .thenReturn(new PageImpl<>(List.of(alert)));

        mockMvc.perform(get("/api/v1/alerts"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].id").value(101))
            .andExpect(jsonPath("$.content[0].title").value("SLA Breach Alert"))
            .andExpect(jsonPath("$.content[0].severity").value("CRITICAL"));
    }

    @Test
    @WithMockUser(username = "sre@example.com")
    @DisplayName("POST /api/v1/alerts/{id}/acknowledge marks alert acknowledged")
    void testAcknowledgeAlert() throws Exception {
        when(tenantAccessValidator.resolveTenantId(any())).thenReturn(1L);

        AlertResponse ack = AlertResponse.builder()
            .id(101L)
            .tenantId(1L)
            .status(AlertStatus.ACKNOWLEDGED)
            .acknowledgedBy("sre@example.com")
            .acknowledgedAt(Instant.now())
            .build();

        when(alertingService.acknowledgeAlert(eq(1L), eq(101L), any())).thenReturn(ack);

        AcknowledgeAlertRequest req = new AcknowledgeAlertRequest("sre@example.com");

        mockMvc.perform(post("/api/v1/alerts/101/acknowledge")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(101))
            .andExpect(jsonPath("$.status").value("ACKNOWLEDGED"))
            .andExpect(jsonPath("$.acknowledgedBy").value("sre@example.com"));
    }

    @Test
    @WithMockUser(username = "sre@example.com")
    @DisplayName("POST /api/v1/alerts/{id}/resolve marks alert resolved")
    void testResolveAlert() throws Exception {
        when(tenantAccessValidator.resolveTenantId(any())).thenReturn(1L);

        AlertResponse res = AlertResponse.builder()
            .id(101L)
            .tenantId(1L)
            .status(AlertStatus.RESOLVED)
            .resolvedBy("sre@example.com")
            .resolvedAt(Instant.now())
            .resolutionNotes("Capacity scaled up")
            .build();

        when(alertingService.resolveAlert(eq(1L), eq(101L), any(), any())).thenReturn(res);

        ResolveAlertRequest req = new ResolveAlertRequest("Capacity scaled up", "sre@example.com");

        mockMvc.perform(post("/api/v1/alerts/101/resolve")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(101))
            .andExpect(jsonPath("$.status").value("RESOLVED"))
            .andExpect(jsonPath("$.resolutionNotes").value("Capacity scaled up"));
    }
}
