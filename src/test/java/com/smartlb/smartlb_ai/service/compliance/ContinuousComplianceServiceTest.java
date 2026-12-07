package com.smartlb.smartlb_ai.service.compliance;

import com.smartlb.smartlb_ai.dto.compliance.*;
import com.smartlb.smartlb_ai.entity.AuditEvent;
import com.smartlb.smartlb_ai.entity.EdgeRule;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.EdgeRuleAction;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.repository.AuditEventRepository;
import com.smartlb.smartlb_ai.repository.EdgeRuleRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ContinuousComplianceService Unit Tests")
class ContinuousComplianceServiceTest {

    @Mock private AuditEventRepository auditEventRepository;
    @Mock private WebsiteRepository websiteRepository;
    @Mock private EdgeRuleRepository edgeRuleRepository;
    @Mock private TenantAccessValidator accessValidator;
    @Mock private AuditLoggingService auditLoggingService;

    private ContinuousComplianceService complianceService;

    private User testUser;
    private Website testWebsite;

    @BeforeEach
    void setUp() {
        complianceService = new ContinuousComplianceService(
            auditEventRepository,
            websiteRepository,
            edgeRuleRepository,
            accessValidator,
            auditLoggingService
        );

        testUser = User.builder()
            .id(1L)
            .email("auditor@smartlb.ai")
            .role(Role.ADMIN)
            .build();

        testWebsite = Website.builder()
            .id(100L)
            .name("Acme Store")
            .domain("shop.acme.com")
            .build();
    }

    @Test
    @DisplayName("evaluateControls() returns 13 controls across SOC 2, ISO 27001, and PCI-DSS")
    void testEvaluateControls() {
        when(websiteRepository.findByTenantId(1L)).thenReturn(List.of(testWebsite));
        EdgeRule rateLimitRule = EdgeRule.builder()
            .id(10L)
            .websiteId(100L)
            .name("Rate Limiter")
            .action(EdgeRuleAction.RATE_LIMIT)
            .priority(1)
            .build();
        when(edgeRuleRepository.findByWebsiteIdOrderByPriorityAsc(100L)).thenReturn(List.of(rateLimitRule));

        List<ComplianceControlDto> controls = complianceService.evaluateControls(1L);

        assertThat(controls).hasSize(13);
        assertThat(controls).anyMatch(c -> c.controlId().equals("SOC2-CC6.1") && c.status() == ControlStatus.PASS);
        assertThat(controls).anyMatch(c -> c.controlId().equals("SOC2-CC6.6") && c.status() == ControlStatus.PASS);
        assertThat(controls).anyMatch(c -> c.controlId().equals("ISO-A.8.20") && c.status() == ControlStatus.PASS);
        assertThat(controls).anyMatch(c -> c.controlId().equals("PCI-REQ-4.2") && c.status() == ControlStatus.PASS);
        assertThat(controls).anyMatch(c -> c.controlId().equals("PCI-REQ-10.2") && c.status() == ControlStatus.PASS);

        verify(accessValidator).verifyTenantAccess(1L);
    }

    @Test
    @DisplayName("getPostureSummary() calculates overall score and framework counts")
    void testGetPostureSummary() {
        when(websiteRepository.findByTenantId(1L)).thenReturn(List.of(testWebsite));
        when(edgeRuleRepository.findByWebsiteIdOrderByPriorityAsc(100L)).thenReturn(List.of());

        CompliancePostureSummaryDto posture = complianceService.getPostureSummary(1L);

        assertThat(posture.tenantId()).isEqualTo(1L);
        assertThat(posture.totalControls()).isEqualTo(13);
        assertThat(posture.overallScorePercent()).isGreaterThan(90.0);
        assertThat(posture.frameworkSummaries()).containsKeys("SOC2_TYPE_II", "ISO_27001", "PCI_DSS_V4");
    }

    @Test
    @DisplayName("verifyAuditHashChain() computes cryptographic SHA-256 chain over audit records")
    void testVerifyAuditHashChain() {
        AuditEvent event1 = AuditEvent.builder()
            .eventId("AUD-01")
            .timestamp(Instant.now().minusSeconds(60))
            .action("TENANT_CREATED")
            .actorEmail("admin@acme.com")
            .resourceType("TENANT")
            .status(AuditStatus.SUCCESS)
            .build();

        AuditEvent event2 = AuditEvent.builder()
            .eventId("AUD-02")
            .timestamp(Instant.now().minusSeconds(30))
            .action("EDGE_RULE_CREATED")
            .actorEmail("admin@acme.com")
            .resourceType("EDGE_RULE")
            .status(AuditStatus.SUCCESS)
            .build();

        when(auditEventRepository.findByTenantId(eq(1L), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(event1, event2)));

        ComplianceEvidenceBundleDto.HashChainVerificationResult result = complianceService.verifyAuditHashChain(1L);

        assertThat(result.verified()).isTrue();
        assertThat(result.recordsEvaluated()).isEqualTo(2);
        assertThat(result.latestHash()).isNotEmpty();
        assertThat(result.statusMessage()).contains("verified successfully");
    }

    @Test
    @DisplayName("generateEvidenceBundle() produces signed report and records COMPLIANCE audit log")
    void testGenerateEvidenceBundle() {
        when(accessValidator.getCurrentUser()).thenReturn(testUser);
        when(websiteRepository.findByTenantId(1L)).thenReturn(List.of());
        when(auditEventRepository.findByTenantId(eq(1L), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of()));

        ComplianceEvidenceBundleDto bundle = complianceService.generateEvidenceBundle(1L);

        assertThat(bundle.bundleId()).startsWith("EVD-");
        assertThat(bundle.tenantId()).isEqualTo(1L);
        assertThat(bundle.signatureHash()).isNotEmpty();
        assertThat(bundle.signer()).contains("SmartLB-AI");
        assertThat(bundle.activeSecuritySnapshot()).containsKey("tlsEnforcement");
        assertThat(bundle.activeSecuritySnapshot()).containsKey("podSecurityLevel");

        verify(auditLoggingService).logEvent(
            eq(AuditCategory.COMPLIANCE),
            eq("COMPLIANCE_EVIDENCE_BUNDLE_EXPORTED"),
            eq("auditor@smartlb.ai"),
            anyString(),
            eq(1L),
            eq(1L),
            eq("EVIDENCE_BUNDLE"),
            eq(bundle.bundleId()),
            eq(AuditStatus.SUCCESS),
            anyMap(),
            anyString(),
            anyString()
        );
    }
}
