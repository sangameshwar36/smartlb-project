package com.smartlb.smartlb_ai.service.governance;

import com.smartlb.smartlb_ai.dto.governance.ComplianceControlResponse;
import com.smartlb.smartlb_ai.dto.governance.ComplianceEvidenceRequest;
import com.smartlb.smartlb_ai.dto.governance.ComplianceEvidenceResponse;
import com.smartlb.smartlb_ai.entity.ComplianceControl;
import com.smartlb.smartlb_ai.entity.ComplianceEvidence;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.ComplianceControlRepository;
import com.smartlb.smartlb_ai.repository.ComplianceEvidenceRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class ComplianceEvidenceService {

    private final ComplianceControlRepository controlRepository;
    private final ComplianceEvidenceRepository evidenceRepository;
    private final AuditLoggingService auditLoggingService;

    @Autowired
    public ComplianceEvidenceService(
            ComplianceControlRepository controlRepository,
            ComplianceEvidenceRepository evidenceRepository,
            AuditLoggingService auditLoggingService) {
        this.controlRepository = controlRepository;
        this.evidenceRepository = evidenceRepository;
        this.auditLoggingService = auditLoggingService;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void bootstrapStandardControls() {
        if (controlRepository.findByControlCode("AC-1").isEmpty()) {
            controlRepository.save(ComplianceControl.builder()
                    .controlCode("AC-1")
                    .title("Access Control Policy and Procedures")
                    .category("Access Control")
                    .description(
                            "Establishes policy governing user registration, tenant isolation, and administrative privileges.")
                    .requirementSummary(
                            "All tenant actions strictly partitioned; administrative endpoints protected with ROLE_ADMIN.")
                    .build());
        }

        if (controlRepository.findByControlCode("AU-2").isEmpty()) {
            controlRepository.save(ComplianceControl.builder()
                    .controlCode("AU-2")
                    .title("Event Logging and Central Audit Record Generation")
                    .category("Audit and Accountability")
                    .description(
                            "Captures timestamped, tamper-evident audit records for all authentication and privileged admin modifications.")
                    .requirementSummary(
                            "Immutable audit log capturing actor, role, tenant, category, and sanitized metadata.")
                    .build());
        }

        if (controlRepository.findByControlCode("SC-7").isEmpty()) {
            controlRepository.save(ComplianceControl.builder()
                    .controlCode("SC-7")
                    .title("Boundary Protection and Reverse Proxy Traffic Isolation")
                    .category("System and Communications Protection")
                    .description(
                            "SmartLB-AI ingress reverse proxy strictly inspects incoming host headers and routes exclusively to verified upstreams.")
                    .requirementSummary(
                            "Host header validation, circuit breaker fault isolation, and cross-region failover protection.")
                    .build());
        }

        if (controlRepository.findByControlCode("CP-9").isEmpty()) {
            controlRepository.save(ComplianceControl.builder()
                    .controlCode("CP-9")
                    .title("Information System Backup and Disaster Recovery")
                    .category("Contingency Planning")
                    .description("Continuous transactional replication and automated database backup verification.")
                    .requirementSummary("RPO < 5 minutes, RTO < 15 minutes, automated backup health checks.")
                    .build());
        }

        if (controlRepository.findByControlCode("IA-2").isEmpty()) {
            controlRepository.save(ComplianceControl.builder()
                    .controlCode("IA-2")
                    .title("Identification and Authentication (JWT & RBAC)")
                    .category("Identification and Authentication")
                    .description(
                            "Requires cryptographically signed JWT tokens with expiration and rate-limiting brute force protection.")
                    .requirementSummary(
                            "HMAC-SHA256 signature verification, failed login spike alerting, and lockout policy.")
                    .build());
        }
        log.info("[COMPLIANCE BOOTSTRAP] Standard compliance controls verified");
    }

    @Transactional
    public ComplianceEvidence registerEvidence(ComplianceEvidenceRequest req, String collectorEmail) {
        controlRepository.findByControlCode(req.controlCode())
                .orElseThrow(() -> new ResourceNotFoundException("Compliance control not found: " + req.controlCode()));

        ComplianceEvidence evidence = ComplianceEvidence.builder()
                .controlCode(req.controlCode())
                .title(req.title())
                .evidenceType(req.evidenceType() != null ? req.evidenceType() : "SYSTEM_SNAPSHOT")
                .collectedAt(Instant.now())
                .collectedBy(collectorEmail != null ? collectorEmail : "SYSTEM")
                .storageReference(req.storageReference())
                .status("VALID")
                .notes(req.notes())
                .build();

        ComplianceEvidence saved = evidenceRepository.save(evidence);
        log.info("[EVIDENCE REGISTERED] control={} title={} collector={}", saved.getControlCode(), saved.getTitle(),
                saved.getCollectedBy());

        auditLoggingService.logEvent(
                AuditCategory.GOVERNANCE,
                "COMPLIANCE_EVIDENCE_REGISTERED",
                collectorEmail,
                "ROLE_ADMIN",
                null,
                null,
                "ComplianceEvidence",
                String.valueOf(saved.getId()),
                AuditStatus.SUCCESS,
                Map.of("controlCode", saved.getControlCode(), "title", saved.getTitle()),
                null,
                null);

        return saved;
    }

    public List<ComplianceControlResponse> getAllControls() {
        return controlRepository.findAll().stream().map(this::toControlResponse).toList();
    }

    public List<ComplianceEvidenceResponse> getEvidenceForControl(String controlCode) {
        return evidenceRepository.findByControlCode(controlCode).stream().map(this::toEvidenceResponse).toList();
    }

    public Page<ComplianceEvidenceResponse> getAllEvidence(Pageable pageable) {
        return evidenceRepository.findAll(pageable).map(this::toEvidenceResponse);
    }

    public long countControls() {
        return controlRepository.count();
    }

    public long countValidEvidence() {
        return evidenceRepository.findAll().stream()
                .filter(e -> "VALID".equalsIgnoreCase(e.getStatus()))
                .count();
    }

    public ComplianceControlResponse toControlResponse(ComplianceControl c) {
        return new ComplianceControlResponse(
                c.getId(),
                c.getControlCode(),
                c.getTitle(),
                c.getCategory(),
                c.getDescription(),
                c.getRequirementSummary());
    }

    public ComplianceEvidenceResponse toEvidenceResponse(ComplianceEvidence e) {
        return new ComplianceEvidenceResponse(
                e.getId(),
                e.getControlCode(),
                e.getTitle(),
                e.getEvidenceType(),
                e.getCollectedAt(),
                e.getCollectedBy(),
                e.getStorageReference(),
                e.getStatus(),
                e.getNotes());
    }
}
