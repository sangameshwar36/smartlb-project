package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.compliance.*;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.compliance.ContinuousComplianceService;
import com.smartlb.smartlb_ai.service.compliance.PolicyAsCodeEngine;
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
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = ComplianceController.class,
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
@ActiveProfiles("test")
@Import(ComplianceControllerTest.TestSecurityConfig.class)
@DisplayName("ComplianceController WebMvc Tests")
class ComplianceControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean private ContinuousComplianceService complianceService;
    @MockitoBean private PolicyAsCodeEngine policyAsCodeEngine;
    @MockitoBean private TenantAccessValidator tenantAccessValidator;

    @Test
    @WithMockUser(username = "auditor@acme.com", roles = {"ADMIN"})
    @DisplayName("GET /api/v1/tenants/1/compliance/posture returns posture summary")
    void testGetPostureSummary() throws Exception {
        CompliancePostureSummaryDto posture = new CompliancePostureSummaryDto(
            1L, 96.2, 13, 12, 1, 0,
            Map.of("SOC2_TYPE_II", Map.of("scorePercent", 98.0)),
            Instant.now()
        );

        when(complianceService.getPostureSummary(1L)).thenReturn(posture);

        mockMvc.perform(get("/api/v1/tenants/1/compliance/posture"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.overallScorePercent").value(96.2))
            .andExpect(jsonPath("$.totalControls").value(13))
            .andExpect(jsonPath("$.passedCount").value(12));
    }

    @Test
    @WithMockUser(username = "auditor@acme.com", roles = {"ADMIN"})
    @DisplayName("GET /api/v1/tenants/1/compliance/controls returns list of evaluated controls")
    void testGetControls() throws Exception {
        ComplianceControlDto control = new ComplianceControlDto(
            "SOC2-CC6.1", ComplianceFramework.SOC2_TYPE_II,
            "Access Control", "RBAC policy", ControlStatus.PASS,
            "Enforced by TenantAccessValidator", "None required", Instant.now()
        );

        when(complianceService.evaluateControls(1L)).thenReturn(List.of(control));

        mockMvc.perform(get("/api/v1/tenants/1/compliance/controls"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].controlId").value("SOC2-CC6.1"))
            .andExpect(jsonPath("$[0].status").value("PASS"));
    }

    @Test
    @WithMockUser(username = "auditor@acme.com", roles = {"ADMIN"})
    @DisplayName("POST /api/v1/tenants/1/compliance/evidence-bundle returns signed bundle")
    void testExportEvidenceBundle() throws Exception {
        ComplianceEvidenceBundleDto bundle = new ComplianceEvidenceBundleDto(
            "EVD-12345678", 1L, Instant.now(),
            "SmartLB-AI Authority", "sha256_mock_sig",
            new ComplianceEvidenceBundleDto.HashChainVerificationResult(true, 10, "sha256_hash", "Verified"),
            new CompliancePostureSummaryDto(1L, 95.0, 13, 12, 1, 0, Map.of(), Instant.now()),
            List.of(),
            Map.of("tlsEnforcement", "TLS 1.3")
        );

        when(complianceService.generateEvidenceBundle(1L)).thenReturn(bundle);

        mockMvc.perform(post("/api/v1/tenants/1/compliance/evidence-bundle").with(csrf()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.bundleId").value("EVD-12345678"))
            .andExpect(jsonPath("$.signatureHash").value("sha256_mock_sig"));
    }

    @Test
    @WithMockUser(username = "auditor@acme.com", roles = {"ADMIN"})
    @DisplayName("POST /api/v1/tenants/1/compliance/policy-evaluate evaluates policy-as-code")
    void testEvaluatePolicy() throws Exception {
        PolicyEvaluationRequest request = new PolicyEvaluationRequest(true, true, true, true, null);
        PolicyEvaluationResult result = new PolicyEvaluationResult(true, List.of(), 4, List.of("PCI_DSS_V4"));

        when(policyAsCodeEngine.evaluate(any())).thenReturn(result);

        mockMvc.perform(post("/api/v1/tenants/1/compliance/policy-evaluate")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.allowed").value(true))
            .andExpect(jsonPath("$.evaluatedRulesCount").value(4));
    }
}
