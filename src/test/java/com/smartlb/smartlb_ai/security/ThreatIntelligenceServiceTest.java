package com.smartlb.smartlb_ai.security;

import com.smartlb.smartlb_ai.dto.security.ThreatIndicatorRequest;
import com.smartlb.smartlb_ai.entity.ThreatIndicator;
import com.smartlb.smartlb_ai.enums.ThreatIndicatorType;
import com.smartlb.smartlb_ai.enums.ThreatSeverity;
import com.smartlb.smartlb_ai.repository.ThreatIndicatorRepository;
import com.smartlb.smartlb_ai.service.security.ThreatIntelligenceService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Threat Intelligence and IP Reputation Engine Tests")
class ThreatIntelligenceServiceTest {

    @Mock
    private ThreatIndicatorRepository threatRepository;

    @InjectMocks
    private ThreatIntelligenceService threatService;

    @Test
    @DisplayName("Should evaluate clean IP with zero score")
    void testEvaluateCleanIp() {
        when(threatRepository.findByIndicatorValueAndActiveTrue("198.51.100.1")).thenReturn(Optional.empty());

        ThreatIntelligenceService.IpReputationResult result = threatService.evaluateIpReputation("198.51.100.1");

        assertThat(result.isThreat()).isFalse();
        assertThat(result.reputationScore()).isEqualTo(0);
        assertThat(result.ipAddress()).isEqualTo("198.51.100.1");
    }

    @Test
    @DisplayName("Should evaluate known malicious indicator and cache score")
    void testEvaluateMaliciousIp() {
        ThreatIndicator indicator = ThreatIndicator.builder()
                .indicatorUuid("threat-1")
                .indicatorType(ThreatIndicatorType.DDOS_SOURCE)
                .indicatorValue("203.0.113.50")
                .reputationScore(95)
                .severity(ThreatSeverity.CRITICAL)
                .description("Known Mirai C2 IP")
                .source("EmergingThreats")
                .build();

        when(threatRepository.findByIndicatorValueAndActiveTrue("203.0.113.50")).thenReturn(Optional.of(indicator));

        ThreatIntelligenceService.IpReputationResult result = threatService.evaluateIpReputation("203.0.113.50");

        assertThat(result.isThreat()).isTrue();
        assertThat(result.reputationScore()).isEqualTo(95);
        assertThat(result.threatType()).isEqualTo("DDOS_SOURCE");

        // Second evaluation should hit fast in-memory cache
        ThreatIntelligenceService.IpReputationResult cached = threatService.evaluateIpReputation("203.0.113.50");
        assertThat(cached.isThreat()).isTrue();
        assertThat(cached.reputationScore()).isEqualTo(95);
    }

    @Test
    @DisplayName("Should register new threat indicator")
    void testRegisterIndicator() {
        ThreatIndicatorRequest request = ThreatIndicatorRequest.builder()
                .indicatorType(ThreatIndicatorType.CREDENTIAL_STUFFER)
                .indicatorValue("198.51.100.99")
                .severity(ThreatSeverity.HIGH)
                .reputationScore(88)
                .description("Tor Exit Node / Brute Force")
                .source("Spamhaus")
                .build();

        when(threatRepository.save(any(ThreatIndicator.class))).thenAnswer(i -> {
            ThreatIndicator ti = i.getArgument(0);
            ti.setId(1L);
            return ti;
        });

        ThreatIndicator response = threatService.registerThreatIndicator(request);

        assertThat(response).isNotNull();
        assertThat(response.getIndicatorValue()).isEqualTo("198.51.100.99");
        assertThat(response.getReputationScore()).isEqualTo(88);
        verify(threatRepository).save(any(ThreatIndicator.class));
    }
}
