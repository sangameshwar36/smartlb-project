package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.aiops.*;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.aiops.AutonomousSelfHealingService;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = AiOpsController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {
            JwtAuthenticationFilter.class,
            ApiKeyAuthenticationFilter.class
        }
    )
)
@ActiveProfiles("test")
@Import(AiOpsControllerTest.SecurityTestConfig.class)
@DisplayName("AiOpsController WebMvc Tests")
class AiOpsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AutonomousSelfHealingService selfHealingService;

    @MockitoBean
    private TenantAccessValidator tenantAccessValidator;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;

    @TestConfiguration
    @EnableMethodSecurity(prePostEnabled = true)
    static class SecurityTestConfig {}

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    @DisplayName("GET /api/v1/aiops/incidents returns list of incidents")
    void testGetIncidents() throws Exception {
        AiOpsIncidentDto incident = AiOpsIncidentDto.builder()
            .incidentId("INC-001")
            .tenantId(1L)
            .title("Test Degradation")
            .severity("CRITICAL")
            .status(RemediationStatus.PENDING_APPROVAL)
            .autonomyMode(AutonomyMode.APPROVAL_REQUIRED)
            .createdAt(Instant.now())
            .build();

        when(selfHealingService.getIncidents(1L)).thenReturn(List.of(incident));

        mockMvc.perform(get("/api/v1/aiops/incidents?tenantId=1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].incidentId").value("INC-001"))
            .andExpect(jsonPath("$[0].severity").value("CRITICAL"));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    @DisplayName("POST /api/v1/aiops/diagnose executes multi-signal scan")
    void testTriggerDiagnosis() throws Exception {
        when(selfHealingService.diagnoseIncidents(1L)).thenReturn(List.of());

        mockMvc.perform(post("/api/v1/aiops/diagnose?tenantId=1").with(csrf()))
            .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    @DisplayName("GET and PUT /api/v1/aiops/autonomy-policy manages policy")
    void testAutonomyPolicyEndpoints() throws Exception {
        AutonomyPolicyDto policy = AutonomyPolicyDto.builder()
            .tenantId(1L)
            .mode(AutonomyMode.APPROVAL_REQUIRED)
            .cooldownSeconds(300)
            .maxBlastRadiusPct(25)
            .autoRollbackOnFailure(true)
            .allowedPlaybooks(Set.of(PlaybookType.UPSTREAM_POOL_DEGRADATION))
            .build();

        when(selfHealingService.getAutonomyPolicy(1L)).thenReturn(policy);
        when(selfHealingService.updateAutonomyPolicy(eq(1L), any())).thenReturn(policy);

        mockMvc.perform(get("/api/v1/aiops/autonomy-policy?tenantId=1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.mode").value("APPROVAL_REQUIRED"));

        mockMvc.perform(put("/api/v1/aiops/autonomy-policy?tenantId=1")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "tenantId": 1,
                      "mode": "APPROVAL_REQUIRED",
                      "cooldownSeconds": 300,
                      "maxBlastRadiusPct": 25,
                      "autoRollbackOnFailure": true
                    }
                    """))
            .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "viewer", roles = {"USER"})
    @DisplayName("POST /api/v1/aiops/remediate forbids non-admin users")
    void testRemediateForbiddenForRegularUsers() throws Exception {
        mockMvc.perform(post("/api/v1/aiops/remediate?tenantId=1")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "incidentId": "INC-001",
                      "approvedBy": "viewer"
                    }
                    """))
            .andExpect(status().isForbidden());
    }
}
