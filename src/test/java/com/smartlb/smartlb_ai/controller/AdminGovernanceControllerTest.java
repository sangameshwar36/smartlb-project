package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.governance.AuditEventResponse;
import com.smartlb.smartlb_ai.dto.governance.ComplianceControlResponse;
import com.smartlb.smartlb_ai.dto.governance.SecurityPolicyResponse;
import com.smartlb.smartlb_ai.entity.SecurityIncident;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.PolicyCategory;
import com.smartlb.smartlb_ai.enums.SecurityIncidentStatus;
import com.smartlb.smartlb_ai.enums.SecuritySeverity;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.governance.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = AdminGovernanceController.class, excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = {
        JwtAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class }))
@Import(AdminGovernanceControllerTest.TestSecurityConfig.class)
@DisplayName("AdminGovernanceController REST API Tests")
class AdminGovernanceControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuditLoggingService auditLoggingService;
    @MockitoBean
    private SecurityMonitoringService securityMonitoringService;
    @MockitoBean
    private SecurityIncidentService securityIncidentService;
    @MockitoBean
    private AccessReviewService accessReviewService;
    @MockitoBean
    private GovernancePolicyService governancePolicyService;
    @MockitoBean
    private ComplianceEvidenceService complianceEvidenceService;
    @MockitoBean
    private AdministrativeApprovalService administrativeApprovalService;
    @MockitoBean
    private DataRetentionService dataRetentionService;

    @Test
    @WithMockUser(username = "admin@smartlb.ai", roles = "ADMIN")
    @DisplayName("GET /overview with ROLE_ADMIN returns 200 OK and metrics")
    void testGetOverview_Admin_ReturnsOk() throws Exception {
        when(securityMonitoringService.getUnresolvedCount()).thenReturn(3L);
        when(securityIncidentService.getOpenIncidentCount()).thenReturn(1L);
        when(accessReviewService.getPendingCount()).thenReturn(5L);
        when(administrativeApprovalService.getPendingCount()).thenReturn(2L);
        when(complianceEvidenceService.countControls()).thenReturn(5L);
        when(complianceEvidenceService.countValidEvidence()).thenReturn(4L);
        when(governancePolicyService.getActivePolicyCount()).thenReturn(3L);

        mockMvc.perform(get("/api/v1/admin/governance/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unresolvedSecurityEvents").value(3))
                .andExpect(jsonPath("$.openIncidentsCount").value(1))
                .andExpect(jsonPath("$.pendingAccessReviewsCount").value(5))
                .andExpect(jsonPath("$.pendingApprovalsCount").value(2))
                .andExpect(jsonPath("$.totalComplianceControls").value(5))
                .andExpect(jsonPath("$.validEvidenceCount").value(4))
                .andExpect(jsonPath("$.activePoliciesCount").value(3));
    }

    @Test
    @WithMockUser(username = "customer@smartlb.ai", roles = "CUSTOMER")
    @DisplayName("GET /overview with ROLE_CUSTOMER is denied with 403 Forbidden")
    void testGetOverview_Customer_Forbidden() throws Exception {
        mockMvc.perform(get("/api/v1/admin/governance/overview"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@smartlb.ai", roles = "ADMIN")
    @DisplayName("GET /audit-logs returns paginated audit records")
    void testGetAuditLogs_ReturnsPage() throws Exception {
        AuditEventResponse resp = new AuditEventResponse(
                1L, "AUD-100", Instant.now(), 1L, "admin@smartlb.ai", "ROLE_ADMIN",
                10L, "LOGIN", AuditCategory.AUTHENTICATION, "User", "1",
                AuditStatus.SUCCESS, "127.0.0.1", "c1", "{}");

        when(auditLoggingService.getAuditLogs(any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(resp), PageRequest.of(0, 20), 1));

        mockMvc.perform(get("/api/v1/admin/governance/audit-logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].eventId").value("AUD-100"))
                .andExpect(jsonPath("$.content[0].action").value("LOGIN"));
    }

    @Test
    @WithMockUser(username = "admin@smartlb.ai", roles = "ADMIN")
    @DisplayName("GET /audit-logs/export with format=csv returns CSV content")
    void testExportAuditLogs_ReturnsCsv() throws Exception {
        AuditEventResponse resp = new AuditEventResponse(
                1L, "AUD-100", Instant.now(), 1L, "admin@smartlb.ai", "ROLE_ADMIN",
                10L, "LOGIN", AuditCategory.AUTHENTICATION, "User", "1",
                AuditStatus.SUCCESS, "127.0.0.1", "c1", "{}");
        when(auditLoggingService.getRecentAuditLogs()).thenReturn(List.of(resp));

        mockMvc.perform(get("/api/v1/admin/governance/audit-logs/export").param("format", "csv"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"audit_logs.csv\""))
                .andExpect(content().contentType("text/csv"));
    }

    @Test
    @WithMockUser(username = "admin@smartlb.ai", roles = "ADMIN")
    @DisplayName("GET /policies returns active policies")
    void testGetPolicies_ReturnsList() throws Exception {
        SecurityPolicyResponse p = new SecurityPolicyResponse(
                1L, "AUTH_LOCKOUT", "Auth Lockout", PolicyCategory.AUTHENTICATION,
                1, "desc", "{}", "admin@smartlb.ai", true, Instant.now(), Instant.now());
        when(governancePolicyService.getAllPolicies()).thenReturn(List.of(p));

        mockMvc.perform(get("/api/v1/admin/governance/policies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].policyKey").value("AUTH_LOCKOUT"));
    }

    @Test
    @WithMockUser(username = "admin@smartlb.ai", roles = "ADMIN")
    @DisplayName("GET /compliance/controls returns list of controls")
    void testGetComplianceControls_ReturnsList() throws Exception {
        ComplianceControlResponse c = new ComplianceControlResponse(
                1L, "AC-1", "Access Control Policy", "Access Control", "description", "summary");
        when(complianceEvidenceService.getAllControls()).thenReturn(List.of(c));

        mockMvc.perform(get("/api/v1/admin/governance/compliance/controls"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].controlCode").value("AC-1"));
    }
}
