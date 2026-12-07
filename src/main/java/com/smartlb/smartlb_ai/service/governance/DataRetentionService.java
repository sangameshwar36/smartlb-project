package com.smartlb.smartlb_ai.service.governance;

import com.smartlb.smartlb_ai.entity.RetentionPolicy;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.SecurityIncidentStatus;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.AuditEventRepository;
import com.smartlb.smartlb_ai.repository.RetentionPolicyRepository;
import com.smartlb.smartlb_ai.repository.SecurityEventRepository;
import com.smartlb.smartlb_ai.repository.SecurityIncidentRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class DataRetentionService {

    private final RetentionPolicyRepository retentionPolicyRepository;
    private final AuditEventRepository auditEventRepository;
    private final SecurityEventRepository securityEventRepository;
    private final SecurityIncidentRepository securityIncidentRepository;
    private final AuditLoggingService auditLoggingService;

    @Autowired
    public DataRetentionService(
            RetentionPolicyRepository retentionPolicyRepository,
            AuditEventRepository auditEventRepository,
            SecurityEventRepository securityEventRepository,
            SecurityIncidentRepository securityIncidentRepository,
            AuditLoggingService auditLoggingService) {
        this.retentionPolicyRepository = retentionPolicyRepository;
        this.auditEventRepository = auditEventRepository;
        this.securityEventRepository = securityEventRepository;
        this.securityIncidentRepository = securityIncidentRepository;
        this.auditLoggingService = auditLoggingService;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void bootstrapRetentionPolicies() {
        if (!retentionPolicyRepository.existsByDataCategory("AUDIT_LOGS")) {
            retentionPolicyRepository.save(RetentionPolicy.builder()
                    .dataCategory("AUDIT_LOGS")
                    .retentionDays(365)
                    .isLegalHold(false)
                    .description("Regulatory immutable audit records")
                    .build());
        }

        if (!retentionPolicyRepository.existsByDataCategory("SECURITY_EVENTS")) {
            retentionPolicyRepository.save(RetentionPolicy.builder()
                    .dataCategory("SECURITY_EVENTS")
                    .retentionDays(180)
                    .isLegalHold(false)
                    .description("Security telemetry and anomaly signals")
                    .build());
        }

        if (!retentionPolicyRepository.existsByDataCategory("SECURITY_INCIDENTS")) {
            retentionPolicyRepository.save(RetentionPolicy.builder()
                    .dataCategory("SECURITY_INCIDENTS")
                    .retentionDays(730)
                    .isLegalHold(false)
                    .description("Formal security incident investigation archives")
                    .build());
        }
        log.info("[RETENTION BOOTSTRAP] Default retention policies verified");
    }

    @Transactional
    public Map<String, Long> executePruning() {
        Map<String, Long> summary = new HashMap<>();
        List<RetentionPolicy> policies = retentionPolicyRepository.findAll();

        for (RetentionPolicy p : policies) {
            if (p.isLegalHold()) {
                log.info("[RETENTION] Category {} has active LEGAL HOLD; skipping automated pruning",
                        p.getDataCategory());
                summary.put(p.getDataCategory(), 0L);
                continue;
            }

            Instant cutoff = Instant.now().minus(Duration.ofDays(p.getRetentionDays()));
            long deleted = 0;

            if ("AUDIT_LOGS".equalsIgnoreCase(p.getDataCategory())) {
                deleted = auditEventRepository.deleteByTimestampBefore(cutoff);
            } else if ("SECURITY_EVENTS".equalsIgnoreCase(p.getDataCategory())) {
                deleted = securityEventRepository.deleteByTimestampBefore(cutoff);
            } else if ("SECURITY_INCIDENTS".equalsIgnoreCase(p.getDataCategory())) {
                deleted = securityIncidentRepository.deleteByStatusAndResolvedAtBefore(SecurityIncidentStatus.CLOSED,
                        cutoff);
            }

            summary.put(p.getDataCategory(), deleted);
            log.info("[RETENTION PRUNED] category={} deletedCount={} cutoff={}", p.getDataCategory(), deleted, cutoff);
        }

        auditLoggingService.logEvent(
                AuditCategory.GOVERNANCE,
                "DATA_RETENTION_PRUNING_EXECUTED",
                "SYSTEM",
                "SYSTEM",
                null,
                null,
                "RetentionPolicy",
                "ALL",
                AuditStatus.SUCCESS,
                Map.of("summary", summary),
                null,
                null);

        return summary;
    }

    @Transactional
    public RetentionPolicy setLegalHold(String category, boolean legalHold, String adminEmail) {
        RetentionPolicy policy = retentionPolicyRepository.findByDataCategory(category)
                .orElseThrow(
                        () -> new ResourceNotFoundException("Retention policy not found for category: " + category));

        policy.setLegalHold(legalHold);
        RetentionPolicy saved = retentionPolicyRepository.save(policy);

        log.warn("[LEGAL HOLD] category={} holdStatus={} updatedBy={}", category, legalHold, adminEmail);

        auditLoggingService.logEvent(
                AuditCategory.GOVERNANCE,
                legalHold ? "LEGAL_HOLD_APPLIED" : "LEGAL_HOLD_RELEASED",
                adminEmail,
                "ROLE_ADMIN",
                null,
                null,
                "RetentionPolicy",
                category,
                AuditStatus.SUCCESS,
                Map.of("category", category, "legalHold", legalHold),
                null,
                null);

        return saved;
    }

    public List<RetentionPolicy> getAllRetentionPolicies() {
        return retentionPolicyRepository.findAll();
    }
}
