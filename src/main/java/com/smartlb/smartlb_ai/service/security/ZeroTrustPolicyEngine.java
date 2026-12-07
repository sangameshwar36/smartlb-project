package com.smartlb.smartlb_ai.service.security;

import com.smartlb.smartlb_ai.entity.SecurityPolicyRule;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.entity.UserMfaCredential;
import com.smartlb.smartlb_ai.enums.MfaStatus;
import com.smartlb.smartlb_ai.enums.SecurityPolicyScope;
import com.smartlb.smartlb_ai.repository.SecurityPolicyRuleRepository;
import com.smartlb.smartlb_ai.repository.UserMfaCredentialRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Centralized Zero-Trust Continuous Authorization and Policy Engine.
 * Evaluates access decisions dynamically using "never trust, always verify":
 * <ul>
 *   <li>Continuous identity and session posture</li>
 *   <li>MFA mandate enforcement per tenant/platform policy</li>
 *   <li>Client IP reputation and dynamic access restrictions</li>
 *   <li>Resource and tenant ownership boundary validation</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ZeroTrustPolicyEngine {

    private final SecurityPolicyRuleRepository policyRepository;
    private final UserMfaCredentialRepository mfaCredentialRepository;
    private final ThreatIntelligenceService threatService;
    private final DdosProtectionService ddosService;
    private final TenantAccessValidator accessValidator;
    private final UserRepository userRepository;

    public record AuthorizationDecision(
        boolean authorized,
        String decisionReason,
        boolean mfaChallengeRequired,
        boolean ipRestricted,
        String riskLevel // LOW, MEDIUM, HIGH, CRITICAL
    ) {
        public static AuthorizationDecision allow() {
            return new AuthorizationDecision(true, "Zero-Trust policy satisfied", false, false, "LOW");
        }
        public static AuthorizationDecision deny(String reason, String risk) {
            return new AuthorizationDecision(false, reason, false, false, risk);
        }
        public static AuthorizationDecision requireMfa(String reason) {
            return new AuthorizationDecision(false, reason, true, false, "MEDIUM");
        }
    }

    /**
     * Evaluates continuous zero-trust authorization for a requested tenant and resource operation.
     */
    @Transactional(readOnly = true)
    public AuthorizationDecision evaluateAccess(
        Long userId,
        Long tenantId,
        String clientIp,
        String operationDescription
    ) {
        // 1. IP Reputation & DDoS Evaluation
        if (clientIp != null) {
            DdosProtectionService.DdosCheckResult ddos = ddosService.evaluateClientIp(clientIp, tenantId);
            if (!ddos.allowed()) {
                log.warn("Zero-Trust DENY [IP Policy]: IP {} rejected: {}", clientIp, ddos.reason());
                return AuthorizationDecision.deny(ddos.reason(), "HIGH");
            }

            ThreatIntelligenceService.IpReputationResult rep = threatService.evaluateIpReputation(clientIp);
            if (rep.reputationScore() >= 80) {
                log.warn("Zero-Trust DENY [Threat Reputation]: IP {} scored {} ({})", clientIp, rep.reputationScore(), rep.threatType());
                return AuthorizationDecision.deny("Access denied: Source IP reputation score " + rep.reputationScore() + " exceeds security threshold.", "CRITICAL");
            }
        }

        // 2. User & MFA Policy Evaluation
        if (userId != null) {
            Optional<SecurityPolicyRule> tenantPolicy = tenantId != null
                ? policyRepository.findByScopeAndScopeIdAndActiveTrue(SecurityPolicyScope.TENANT, tenantId)
                : policyRepository.findByScopeAndActiveTrue(SecurityPolicyScope.PLATFORM);

            boolean mfaEnforced = tenantPolicy.map(SecurityPolicyRule::isMfaRequired).orElse(false);

            if (mfaEnforced) {
                Optional<UserMfaCredential> mfaOpt = mfaCredentialRepository.findByUserId(userId);
                if (mfaOpt.isEmpty() || mfaOpt.get().getStatus() != MfaStatus.ENABLED) {
                    log.info("Zero-Trust CHALLENGE [MFA Required]: User {} must complete MFA for tenant {}", userId, tenantId);
                    return AuthorizationDecision.requireMfa("MFA is enforced by security policy. Please complete multi-factor verification.");
                }
            }
        }

        // 3. Multi-Tenant Resource Isolation Check
        if (tenantId != null) {
            try {
                accessValidator.verifyTenantAccess(tenantId);
            } catch (Exception ex) {
                log.warn("Zero-Trust DENY [Tenant Isolation]: {}", ex.getMessage());
                return AuthorizationDecision.deny("Access Denied: Tenant isolation boundary violated", "HIGH");
            }
        }

        return AuthorizationDecision.allow();
    }
}

