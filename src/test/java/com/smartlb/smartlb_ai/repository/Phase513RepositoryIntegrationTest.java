package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@DisplayName("Phase 5.13 Security & Zero-Trust Repositories Integration Tests")
class Phase513RepositoryIntegrationTest {

    @Autowired private UserSessionRepository sessionRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private UserMfaCredentialRepository mfaCredentialRepository;
    @Autowired private ThreatIndicatorRepository threatIndicatorRepository;
    @Autowired private IpAccessRuleRepository ipAccessRuleRepository;
    @Autowired private WafSecurityRuleRepository wafSecurityRuleRepository;
    @Autowired private SecurityPolicyRuleRepository securityPolicyRuleRepository;

    @Test
    @DisplayName("UserSessionRepository persists and finds by sessionUuid and status")
    void testUserSessionRepository() {
        UserSession session = UserSession.builder()
                .sessionUuid("sess_test_123456")
                .userId(1L)
                .userEmail("test@smartlb.io")
                .clientIp("198.51.100.5")
                .userAgent("TestAgent")
                .deviceInfo("Linux Client")
                .status(SessionStatus.ACTIVE)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();

        sessionRepository.save(session);

        Optional<UserSession> found = sessionRepository.findBySessionUuid("sess_test_123456");
        assertThat(found).isPresent();
        assertThat(found.get().getUserEmail()).isEqualTo("test@smartlb.io");

        long activeCount = sessionRepository.countByStatus(SessionStatus.ACTIVE);
        assertThat(activeCount).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("RefreshTokenRepository persists and locates by tokenHash")
    void testRefreshTokenRepository() {
        RefreshToken token = RefreshToken.builder()
                .tokenHash("hash_abcdef1234567890")
                .userId(1L)
                .sessionUuid("sess_test_123456")
                .revoked(false)
                .expiresAt(Instant.now().plusSeconds(86400))
                .build();

        refreshTokenRepository.save(token);

        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash("hash_abcdef1234567890");
        assertThat(found).isPresent();
        assertThat(found.get().getSessionUuid()).isEqualTo("sess_test_123456");
    }

    @Test
    @DisplayName("ThreatIndicatorRepository persists and filters active indicators")
    void testThreatIndicatorRepository() {
        ThreatIndicator indicator = ThreatIndicator.builder()
                .indicatorUuid("threat_test_999")
                .indicatorType(ThreatIndicatorType.MALICIOUS_IP)
                .indicatorValue("203.0.113.88")
                .severity(ThreatSeverity.HIGH)
                .reputationScore(85)
                .source("AbuseIPDB")
                .active(true)
                .firstObservedAt(Instant.now())
                .lastObservedAt(Instant.now())
                .build();

        threatIndicatorRepository.save(indicator);

        Optional<ThreatIndicator> found = threatIndicatorRepository.findByIndicatorValueAndActiveTrue("203.0.113.88");
        assertThat(found).isPresent();
        assertThat(found.get().getReputationScore()).isEqualTo(85);

        long highCount = threatIndicatorRepository.countBySeverityAndActiveTrue(ThreatSeverity.HIGH);
        assertThat(highCount).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("IpAccessRuleRepository persists and resolves platform vs tenant rules")
    void testIpAccessRuleRepository() {
        IpAccessRule platformRule = IpAccessRule.builder()
                .ruleUuid("rule_platform_1")
                .tenantId(null)
                .cidrBlock("192.0.2.0/24")
                .action(IpRuleAction.DENY)
                .description("Block test subnet")
                .createdBy("admin")
                .active(true)
                .build();

        ipAccessRuleRepository.save(platformRule);

        List<IpAccessRule> platformRules = ipAccessRuleRepository.findByTenantIdIsNullAndActiveTrue();
        assertThat(platformRules).isNotEmpty();
        assertThat(platformRules.stream().anyMatch(r -> r.getCidrBlock().equals("192.0.2.0/24"))).isTrue();
    }
}

