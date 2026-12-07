package com.smartlb.smartlb_ai.service.proxy;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.RoutingPolicyRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.routing.BackendEligibilityEvaluator;
import com.smartlb.smartlb_ai.service.routing.RoutingStrategyFactory;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import com.smartlb.smartlb_ai.service.telemetry.TelemetryCollectorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Reverse proxy refuses to route unverified website domains")
class ProxyDomainVerificationTest {

    @Mock private RoutingPolicyRepository routingPolicyRepository;
    @Mock private WebsiteRepository websiteRepository;
    @Mock private BackendServerRepository backendServerRepository;
    @Mock private BackendEligibilityEvaluator backendEligibilityEvaluator;
    @Mock private RoutingStrategyFactory routingStrategyFactory;
    @Mock private BackendStateTracker backendStateTracker;
    @Mock private TelemetryCollectorService telemetryCollectorService;

    private HttpReverseProxyService proxyService;

    @BeforeEach
    void setUp() {
        proxyService = new HttpReverseProxyService(
            new SmartLbProperties(),
            websiteRepository,
            routingPolicyRepository,
            backendServerRepository,
            backendEligibilityEvaluator,
            routingStrategyFactory,
            backendStateTracker,
            telemetryCollectorService
        );
    }

    private MockHttpServletRequest requestFor(String host) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Host", host);
        return request;
    }

    @Test
    @DisplayName("An unverified registration of google.com does not resolve")
    void unverifiedDomainIsNotRouted() {
        Website squatted = Website.builder()
            .id(7L)
            .domain("google.com")
            .status(WebsiteStatus.ACTIVE)
            .domainVerified(false)
            .verificationToken("smartlb-domain-verify=abc")
            .build();
        when(websiteRepository.findByDomain("google.com")).thenReturn(Optional.of(squatted));

        assertThatThrownBy(() -> proxyService.resolveWebsite(requestFor("google.com:443")))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasMessageContaining("No verified website");

        MockHttpServletRequest viaOverride = new MockHttpServletRequest();
        viaOverride.addHeader("X-SmartLB-Domain", "GOOGLE.com");
        assertThatThrownBy(() -> proxyService.resolveWebsite(viaOverride))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("A verified domain resolves normally")
    void verifiedDomainIsRouted() {
        Website verified = Website.builder()
            .id(8L)
            .domain("shop.acme.com")
            .status(WebsiteStatus.ACTIVE)
            .domainVerified(true)
            .build();
        when(websiteRepository.findByDomain("shop.acme.com")).thenReturn(Optional.of(verified));

        assertThat(proxyService.resolveWebsite(requestFor("shop.acme.com")).getId()).isEqualTo(8L);
    }
}
