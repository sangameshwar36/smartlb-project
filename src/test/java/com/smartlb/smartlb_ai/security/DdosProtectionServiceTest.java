package com.smartlb.smartlb_ai.security;

import com.smartlb.smartlb_ai.entity.IpAccessRule;
import com.smartlb.smartlb_ai.enums.IpRuleAction;
import com.smartlb.smartlb_ai.repository.IpAccessRuleRepository;
import com.smartlb.smartlb_ai.service.security.DdosProtectionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Layered DDoS and Abuse Protection Service Tests")
class DdosProtectionServiceTest {

    @Mock
    private IpAccessRuleRepository ipRuleRepository;

    @InjectMocks
    private DdosProtectionService ddosService;

    @Test
    @DisplayName("Should accurately extract client IP from X-Forwarded-For header")
    void testExtractClientIp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "203.0.113.195, 10.0.0.1");
        request.setRemoteAddr("10.0.0.1");

        String clientIp = ddosService.extractClientIp(request);
        assertThat(clientIp).isEqualTo("203.0.113.195");
    }

    @Test
    @DisplayName("Should permit standard rate traffic")
    void testPermitNormalTraffic() {
        when(ipRuleRepository.findByTenantIdIsNullAndActiveTrue()).thenReturn(Collections.emptyList());

        DdosProtectionService.DdosCheckResult result = ddosService.evaluateClientIp("198.51.100.22", null);
        assertThat(result.allowed()).isTrue();
    }

    @Test
    @DisplayName("Should deny traffic when IP matches explicit DENY rule")
    void testDenyExplicitDenyRule() {
        IpAccessRule denyRule = new IpAccessRule();
        denyRule.setCidrBlock("198.51.100.0/24");
        denyRule.setAction(IpRuleAction.DENY);
        denyRule.setActive(true);

        when(ipRuleRepository.findByTenantIdIsNullAndActiveTrue()).thenReturn(List.of(denyRule));

        DdosProtectionService.DdosCheckResult result = ddosService.evaluateClientIp("198.51.100.77", null);
        assertThat(result.allowed()).isFalse();
        assertThat(result.reason()).contains("blocked by security access rule");
    }

    @Test
    @DisplayName("Should enforce temporary ban after exceeding violation threshold")
    void testTriggerTemporaryBan() {
        when(ipRuleRepository.findByTenantIdIsNullAndActiveTrue()).thenReturn(Collections.emptyList());

        String flooderIp = "192.0.2.111";

        // Exceed token bucket
        for (int i = 0; i < 200; i++) {
            ddosService.evaluateClientIp(flooderIp, null);
        }

        // Should now be temporarily banned
        DdosProtectionService.DdosCheckResult result = ddosService.evaluateClientIp(flooderIp, null);
        assertThat(result.allowed()).isFalse();
        assertThat(result.isBanned()).isTrue();
        assertThat(result.banRemainingSeconds()).isGreaterThan(0);
    }
}
