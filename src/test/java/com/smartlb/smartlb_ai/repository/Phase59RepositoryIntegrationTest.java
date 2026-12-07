package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@DisplayName("Phase 5.9 Governance Repositories Integration Tests")
class Phase59RepositoryIntegrationTest {

    @Autowired
    private AuditEventRepository auditEventRepository;
    @Autowired
    private SecurityEventRepository securityEventRepository;
    @Autowired
    private SecurityIncidentRepository securityIncidentRepository;
    @Autowired
    private AccessReviewRepository accessReviewRepository;
    @Autowired
    private SecurityPolicyRepository securityPolicyRepository;
    @Autowired
    private ComplianceControlRepository complianceControlRepository;
    @Autowired
    private ComplianceEvidenceRepository complianceEvidenceRepository;
    @Autowired
    private ApprovalRequestRepository approvalRequestRepository;
    @Autowired
    private RetentionPolicyRepository retentionPolicyRepository;

    @Test
    @DisplayName("AuditEventRepository persists and filters by category and tenant")
    void testAuditEventRepository() {
        AuditEvent event = AuditEvent.builder()
                .eventId("AUD-TEST-99")
                .timestamp(Instant.now())
                .category(AuditCategory.SECURITY)
                .action("THREAT_CONTAINED")
                .actorEmail("soc@smartlb.ai")
                .actorRole("ROLE_ADMIN")
                .tenantId(42L)
                .status(AuditStatus.SUCCESS)
                .metadataJson("{\"test\":true}")
                .build();

        auditEventRepository.save(event);

        Optional<AuditEvent> found = auditEventRepository.findByEventId("AUD-TEST-99");
        assertThat(found).isPresent();
        assertThat(found.get().getAction()).isEqualTo("THREAT_CONTAINED");

        Page<AuditEvent> categoryPage = auditEventRepository.findByCategory(AuditCategory.SECURITY,
                PageRequest.of(0, 10));
        assertThat(categoryPage.getTotalElements()).isGreaterThanOrEqualTo(1);

        Page<AuditEvent> tenantPage = auditEventRepository.findByTenantId(42L, PageRequest.of(0, 10));
        assertThat(tenantPage.getTotalElements()).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("SecurityEventRepository tracks unresolved threat signals")
    void testSecurityEventRepository() {
        SecurityEvent event = SecurityEvent.builder()
                .timestamp(Instant.now())
                .eventType(SecurityEventType.FAILED_LOGIN_SPIKE)
                .severity(SecuritySeverity.HIGH)
                .sourceIp("203.0.113.195")
                .actorEmail("badactor@evil.com")
                .details("10 failed attempts in 2 minutes")
                .resolved(false)
                .build();

        securityEventRepository.save(event);

        assertThat(securityEventRepository.countByResolvedFalse()).isGreaterThanOrEqualTo(1);
        Page<SecurityEvent> page = securityEventRepository.findByResolvedFalse(PageRequest.of(0, 10));
        assertThat(page.getContent()).extracting(SecurityEvent::getSourceIp).contains("203.0.113.195");
    }

    @Test
    @DisplayName("SecurityIncidentRepository supports lifecycle queries and count")
    void testSecurityIncidentRepository() {
        SecurityIncident incident = SecurityIncident.builder()
                .incidentNumber("SEC-TEST-001")
                .title("Suspected Data Exfiltration Attempt")
                .description("Multiple burst requests detected across endpoints")
                .severity(SecuritySeverity.CRITICAL)
                .status(SecurityIncidentStatus.OPEN)
                .actionsTaken("IP rate limited")
                .build();

        securityIncidentRepository.save(incident);

        Optional<SecurityIncident> found = securityIncidentRepository.findByIncidentNumber("SEC-TEST-001");
        assertThat(found).isPresent();
        assertThat(found.get().getSeverity()).isEqualTo(SecuritySeverity.CRITICAL);

        long openCount = securityIncidentRepository.countByStatus(SecurityIncidentStatus.OPEN);
        assertThat(openCount).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("AccessReviewRepository tracks pending reviews and decisions")
    void testAccessReviewRepository() {
        AccessReview review = AccessReview.builder()
                .userId(101L)
                .userEmail("admin-test@smartlb.ai")
                .roleReviewed("ROLE_ADMIN")
                .decision(ReviewDecision.PENDING)
                .reviewDueDate(Instant.now().plus(90, ChronoUnit.DAYS))
                .build();

        accessReviewRepository.save(review);

        assertThat(accessReviewRepository.countByDecision(ReviewDecision.PENDING)).isGreaterThanOrEqualTo(1);
        Page<AccessReview> page = accessReviewRepository.findByDecision(ReviewDecision.PENDING, PageRequest.of(0, 10));
        assertThat(page.getContent()).extracting(AccessReview::getUserEmail).contains("admin-test@smartlb.ai");
    }

    @Test
    @DisplayName("SecurityPolicyRepository manages versioned policy configs")
    void testSecurityPolicyRepository() {
        SecurityPolicy policy = SecurityPolicy.builder()
                .policyKey("TEST_PASSWORD_POLICY")
                .name("Password Complexity Policy")
                .category(PolicyCategory.AUTHENTICATION)
                .version(1)
                .description("Minimum 12 chars with symbol requirement")
                .configurationJson("{\"minLen\":12,\"reqSymbol\":true}")
                .owner("sec@smartlb.ai")
                .isActive(true)
                .build();

        securityPolicyRepository.save(policy);

        assertThat(securityPolicyRepository.existsByPolicyKey("TEST_PASSWORD_POLICY")).isTrue();
        Optional<SecurityPolicy> found = securityPolicyRepository.findByPolicyKey("TEST_PASSWORD_POLICY");
        assertThat(found).isPresent();
        assertThat(found.get().getVersion()).isEqualTo(1);
    }

    @Test
    @DisplayName("ComplianceControlRepository and ComplianceEvidenceRepository link controls with evidence")
    void testComplianceControlAndEvidence() {
        ComplianceControl control = ComplianceControl.builder()
                .controlCode("TST-1")
                .title("Test Control")
                .category("Testing")
                .description("Verification of testing controls")
                .requirementSummary("All unit and integration tests passing")
                .build();

        complianceControlRepository.save(control);

        ComplianceEvidence evidence = ComplianceEvidence.builder()
                .controlCode("TST-1")
                .title("Automated Test Suite Execution Log")
                .evidenceType("CI_RUN_LOG")
                .collectedAt(Instant.now())
                .collectedBy("github-actions@smartlb.ai")
                .storageReference("s3://evidence/test-run-456.json")
                .status("VALID")
                .build();

        complianceEvidenceRepository.save(evidence);

        List<ComplianceEvidence> evidenceList = complianceEvidenceRepository.findByControlCode("TST-1");
        assertThat(evidenceList).hasSize(1);
        assertThat(evidenceList.get(0).getTitle()).isEqualTo("Automated Test Suite Execution Log");
    }

    @Test
    @DisplayName("ApprovalRequestRepository tracks two-person rule approval workflows")
    void testApprovalRequestRepository() {
        ApprovalRequest request = ApprovalRequest.builder()
                .requestType(ApprovalRequestType.PRIVILEGED_ROLE_ASSIGNMENT)
                .targetResource("user:555")
                .requestorEmail("admin1@smartlb.ai")
                .status(ApprovalStatus.PENDING)
                .reason("Assigning SRE role for on-call rotation")
                .expiresAt(Instant.now().plus(48, ChronoUnit.HOURS))
                .build();

        approvalRequestRepository.save(request);

        assertThat(approvalRequestRepository.countByStatus(ApprovalStatus.PENDING)).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("RetentionPolicyRepository stores categories and legal hold flag")
    void testRetentionPolicyRepository() {
        RetentionPolicy policy = RetentionPolicy.builder()
                .dataCategory("TELEMETRY_RAW")
                .retentionDays(60)
                .isLegalHold(true)
                .description("Raw per-request metrics under legal subpoena")
                .build();

        retentionPolicyRepository.save(policy);

        Optional<RetentionPolicy> found = retentionPolicyRepository.findByDataCategory("TELEMETRY_RAW");
        assertThat(found).isPresent();
        assertThat(found.get().isLegalHold()).isTrue();
        assertThat(found.get().getRetentionDays()).isEqualTo(60);
    }
}
