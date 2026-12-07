package com.smartlb.smartlb_ai.security;

import com.smartlb.smartlb_ai.entity.SecurityPolicyRule;
import com.smartlb.smartlb_ai.entity.UserMfaCredential;
import com.smartlb.smartlb_ai.enums.MfaStatus;
import com.smartlb.smartlb_ai.enums.SecurityPolicyScope;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.repository.SecurityPolicyRuleRepository;
import com.smartlb.smartlb_ai.repository.UserMfaCredentialRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.security.DdosProtectionService;
import com.smartlb.smartlb_ai.service.security.ThreatIntelligenceService;
import com.smartlb.smartlb_ai.service.security.ZeroTrustPolicyEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Zero-Trust Continuous Authorization and Policy Engine Tests")
class ZeroTrustPolicyEngineTest {

    @Mock
    private SecurityPolicyRuleRepository policyRepository;

    @Mock
    private UserMfaCredentialRepository mfaCredentialRepository;

    @Mock
    private ThreatIntelligenceService threatService;

    @Mock
    private DdosProtectionService ddosService;

    @Mock
    private TenantAccessValidator accessValidator;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ZeroTrustPolicyEngine policyEngine;

    @BeforeEach
    void setUp() {
        when(ddosService.evaluateClientIp(any(), any())).thenReturn(DdosProtectionService.DdosCheckResult.permit());
        when(threatService.evaluateIpReputation(any())).thenReturn(
                new ThreatIntelligenceService.IpReputationResult("127.0.0.1", 10, false, null, "Clean", "Feed")
        );
    }

    @Test
    @DisplayName("Should permit request when all zero-trust checks pass")
    void testPermitAccess() {
        when(policyRepository.findByScopeAndScopeIdAndActiveTrue(SecurityPolicyScope.TENANT, 1L))
                .thenReturn(Optional.empty());

        ZeroTrustPolicyEngine.AuthorizationDecision decision = policyEngine.evaluateAccess(10L, 1L, "192.168.1.1", "READ");

        assertThat(decision.authorized()).isTrue();
        assertThat(decision.mfaChallengeRequired()).isFalse();
    }

    @Test
    @DisplayName("Should challenge for MFA when tenant security policy mandates MFA and user not verified")
    void testRequireMfaWhenEnforced() {
        SecurityPolicyRule policy = new SecurityPolicyRule();
        policy.setMfaRequired(true);

        when(policyRepository.findByScopeAndScopeIdAndActiveTrue(SecurityPolicyScope.TENANT, 1L))
                .thenReturn(Optional.of(policy));
        when(mfaCredentialRepository.findByUserId(10L)).thenReturn(Optional.empty());

        ZeroTrustPolicyEngine.AuthorizationDecision decision = policyEngine.evaluateAccess(10L, 1L, "192.168.1.1", "ADMIN_WRITE");

        assertThat(decision.authorized()).isFalse();
        assertThat(decision.mfaChallengeRequired()).isTrue();
    }

    @Test
    @DisplayName("Should deny request when IP reputation exceeds critical threshold")
    void testDenyHighReputationRiskIp() {
        when(threatService.evaluateIpReputation("203.0.113.88")).thenReturn(
                new ThreatIntelligenceService.IpReputationResult("203.0.113.88", 92, true, "BOTNET_C2", "Botnet host", "Feed")
        );

        ZeroTrustPolicyEngine.AuthorizationDecision decision = policyEngine.evaluateAccess(10L, 1L, "203.0.113.88", "READ");

        assertThat(decision.authorized()).isFalse();
        assertThat(decision.riskLevel()).isEqualTo("CRITICAL");
        assertThat(decision.decisionReason()).contains("exceeds security threshold");
    }

    @Test
    @DisplayName("Should deny request when tenant isolation check fails")
    void testDenyTenantBoundaryViolation() {
        when(policyRepository.findByScopeAndScopeIdAndActiveTrue(SecurityPolicyScope.TENANT, 2L))
                .thenReturn(Optional.empty());
        doThrow(new AccessDeniedException("Tenant mismatch")).when(accessValidator).verifyTenantAccess(2L);

        ZeroTrustPolicyEngine.AuthorizationDecision decision = policyEngine.evaluateAccess(10L, 2L, "192.168.1.1", "READ");

        assertThat(decision.authorized()).isFalse();
        assertThat(decision.decisionReason()).contains("isolation boundary violated");
    }
}

