package com.smartlb.smartlb_ai.service.governance;

import com.smartlb.smartlb_ai.dto.governance.SecurityPolicyRequest;
import com.smartlb.smartlb_ai.dto.governance.SecurityPolicyResponse;
import com.smartlb.smartlb_ai.entity.SecurityPolicy;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.PolicyCategory;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.SecurityPolicyRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Slf4j
public class GovernancePolicyService {

    private final SecurityPolicyRepository policyRepository;
    private final AuditLoggingService auditLoggingService;

    @Autowired
    public GovernancePolicyService(
            SecurityPolicyRepository policyRepository,
            AuditLoggingService auditLoggingService) {
        this.policyRepository = policyRepository;
        this.auditLoggingService = auditLoggingService;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void bootstrapDefaultPolicies() {
        if (!policyRepository.existsByPolicyKey("AUTH_LOCKOUT_POLICY")) {
            policyRepository.save(SecurityPolicy.builder()
                    .policyKey("AUTH_LOCKOUT_POLICY")
                    .name("Authentication Lockout & Rate Limiting Policy")
                    .category(PolicyCategory.AUTHENTICATION)
                    .version(1)
                    .description(
                            "Enforces 5 failed attempt threshold with 15-minute cool-off and automatic threat event notification.")
                    .configurationJson("{\"maxFailedAttempts\":5,\"lockoutMinutes\":15,\"alertOnSpike\":true}")
                    .owner("security-admin@smartlb.ai")
                    .isActive(true)
                    .build());
            log.info("[POLICY BOOTSTRAP] Created AUTH_LOCKOUT_POLICY");
        }

        if (!policyRepository.existsByPolicyKey("DATA_RETENTION_AUDIT")) {
            policyRepository.save(SecurityPolicy.builder()
                    .policyKey("DATA_RETENTION_AUDIT")
                    .name("Regulatory Audit & Telemetry Retention Policy")
                    .category(PolicyCategory.DATA_RETENTION)
                    .version(1)
                    .description(
                            "Guarantees 365-day immutable storage for security audit records and 90-day retention for traffic telemetry.")
                    .configurationJson(
                            "{\"auditRetentionDays\":365,\"telemetryRetentionDays\":90,\"legalHoldProtection\":true}")
                    .owner("compliance@smartlb.ai")
                    .isActive(true)
                    .build());
            log.info("[POLICY BOOTSTRAP] Created DATA_RETENTION_AUDIT");
        }

        if (!policyRepository.existsByPolicyKey("LEAST_PRIVILEGE_ENFORCEMENT")) {
            policyRepository.save(SecurityPolicy.builder()
                    .policyKey("LEAST_PRIVILEGE_ENFORCEMENT")
                    .name("Least Privilege & Periodic Access Review Policy")
                    .category(PolicyCategory.ACCESS)
                    .version(1)
                    .description(
                            "Requires quarterly re-certification of all privileged administrative roles and separation of duties.")
                    .configurationJson(
                            "{\"reviewCycleDays\":90,\"enforceSeparationOfDuties\":true,\"twoPersonRuleRequired\":true}")
                    .owner("secops@smartlb.ai")
                    .isActive(true)
                    .build());
            log.info("[POLICY BOOTSTRAP] Created LEAST_PRIVILEGE_ENFORCEMENT");
        }
    }

    @Transactional
    public SecurityPolicy saveOrUpdatePolicy(SecurityPolicyRequest req, String adminEmail) {
        Optional<SecurityPolicy> existing = policyRepository.findByPolicyKey(req.policyKey());
        SecurityPolicy policy;

        if (existing.isPresent()) {
            policy = existing.get();
            policy.setName(req.name());
            policy.setCategory(req.category());
            policy.setDescription(req.description());
            policy.setConfigurationJson(req.configurationJson());
            policy.setActive(req.isActive());
            policy.setVersion(policy.getVersion() + 1);
            policy.setOwner(adminEmail != null ? adminEmail : "ADMIN");
        } else {
            policy = SecurityPolicy.builder()
                    .policyKey(req.policyKey())
                    .name(req.name())
                    .category(req.category())
                    .version(1)
                    .description(req.description())
                    .configurationJson(req.configurationJson())
                    .owner(adminEmail != null ? adminEmail : "ADMIN")
                    .isActive(req.isActive())
                    .build();
        }

        SecurityPolicy saved = policyRepository.save(policy);
        log.info("[POLICY SAVED] key={} version={} owner={}", saved.getPolicyKey(), saved.getVersion(),
                saved.getOwner());

        auditLoggingService.logEvent(
                AuditCategory.GOVERNANCE,
                "SECURITY_POLICY_UPDATE",
                adminEmail,
                "ROLE_ADMIN",
                null,
                null,
                "SecurityPolicy",
                saved.getPolicyKey(),
                AuditStatus.SUCCESS,
                Map.of("policyKey", saved.getPolicyKey(), "version", saved.getVersion(), "isActive", saved.isActive()),
                null,
                null);

        return saved;
    }

    public List<SecurityPolicyResponse> getAllPolicies() {
        return policyRepository.findAll().stream().map(this::toResponse).toList();
    }

    public List<SecurityPolicyResponse> getActivePolicies() {
        return policyRepository.findByIsActiveTrue().stream().map(this::toResponse).toList();
    }

    public SecurityPolicyResponse getPolicyByKey(String key) {
        return policyRepository.findByPolicyKey(key)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Security policy not found: " + key));
    }

    public long getActivePolicyCount() {
        return policyRepository.findByIsActiveTrue().size();
    }

    public SecurityPolicyResponse toResponse(SecurityPolicy p) {
        return new SecurityPolicyResponse(
                p.getId(),
                p.getPolicyKey(),
                p.getName(),
                p.getCategory(),
                p.getVersion(),
                p.getDescription(),
                p.getConfigurationJson(),
                p.getOwner(),
                p.isActive(),
                p.getCreatedAt(),
                p.getUpdatedAt());
    }
}
