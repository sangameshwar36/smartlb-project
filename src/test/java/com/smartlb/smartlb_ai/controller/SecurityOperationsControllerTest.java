package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.security.MitigationRequest;
import com.smartlb.smartlb_ai.dto.security.SecurityPostureOverviewResponse;
import com.smartlb.smartlb_ai.dto.security.ThreatIndicatorResponse;
import com.smartlb.smartlb_ai.enums.MitigationActionType;
import com.smartlb.smartlb_ai.enums.ThreatIndicatorType;
import com.smartlb.smartlb_ai.enums.ThreatSeverity;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.security.AutomatedSecurityResponseService;
import com.smartlb.smartlb_ai.service.security.DdosProtectionService;
import com.smartlb.smartlb_ai.service.security.ThreatIntelligenceService;
import com.smartlb.smartlb_ai.service.security.WafInspectionService;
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
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = SecurityOperationsController.class, excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = {
        JwtAuthenticationFilter.class, ApiKeyAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class }))
@Import(SecurityOperationsControllerTest.TestSecurityConfig.class)
@DisplayName("SecurityOperationsController REST API Tests")
class SecurityOperationsControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {
    }

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private AutomatedSecurityResponseService automatedResponseService;

    @MockitoBean
    private ThreatIntelligenceService threatService;

    @MockitoBean
    private DdosProtectionService ddosService;

    @MockitoBean
    private WafInspectionService wafService;

    @MockitoBean
    private TenantAccessValidator accessValidator;

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /api/v1/security/overview returns posture stats")
    void testGetSecurityOverview() throws Exception {
        SecurityPostureOverviewResponse mockOverview = SecurityPostureOverviewResponse.builder()
                .totalActiveThreats(4)
                .blockedRequestsCount(12)
                .wafInterceptionsCount(45)
                .mfaAdoptionRatePercent(85.0)
                .activeSessionsCount(120)
                .threatsBySeverity(Map.of("HIGH", 2L))
                .wafEventsByType(Map.of("SQL_INJECTION", 10L))
                .activeSecurityNotices(List.of("Zero-Trust perimeter active"))
                .build();

        when(automatedResponseService.getSecurityPostureOverview()).thenReturn(mockOverview);

        mockMvc.perform(get("/api/v1/security/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalActiveThreats").value(4))
                .andExpect(jsonPath("$.blockedRequestsCount").value(12))
                .andExpect(jsonPath("$.activeSecurityNotices[0]").value("Zero-Trust perimeter active"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /api/v1/security/threats returns threat indicators")
    void testGetThreats() throws Exception {
        ThreatIndicatorResponse threat = ThreatIndicatorResponse.builder()
                .indicatorUuid("threat-uuid-1")
                .indicatorType(ThreatIndicatorType.MALICIOUS_IP)
                .indicatorValue("198.51.100.99")
                .severity(ThreatSeverity.CRITICAL)
                .reputationScore(95)
                .description("Known scanner")
                .source("AlienVault")
                .firstObservedAt(Instant.now())
                .active(true)
                .build();

        when(threatService.getActiveThreatIndicators()).thenReturn(List.of(threat));

        mockMvc.perform(get("/api/v1/security/threats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].indicatorValue").value("198.51.100.99"))
                .andExpect(jsonPath("$[0].reputationScore").value(95));
    }

    @Test
    @WithMockUser(roles = "ADMIN", username = "admin@platform.com")
    @DisplayName("POST /api/v1/security/mitigate executes mitigation action")
    void testExecuteMitigation() throws Exception {
        MitigationRequest req = MitigationRequest.builder()
                .actionType(MitigationActionType.TEMPORARY_IP_BLOCK)
                .targetIp("203.0.113.11")
                .reason("Abusive brute force attack detected")
                .durationMinutes(15)
                .build();

        when(automatedResponseService.executeMitigation(any(MitigationRequest.class), anyString()))
                .thenReturn("Successfully banned IP 203.0.113.11 for 15 minutes.");

        mockMvc.perform(post("/api/v1/security/mitigate")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Successfully banned IP 203.0.113.11 for 15 minutes."));
    }
}
