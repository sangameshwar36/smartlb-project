package com.smartlb.smartlb_ai.service.proxy;

import com.smartlb.smartlb_ai.entity.RoutingPolicy;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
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

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Routing Policy Resolution and Fallback Regression Tests")
class RoutingPolicyFallbackTest {

    @Mock private RoutingPolicyRepository routingPolicyRepository;
    @Mock private WebsiteRepository websiteRepository;
    @Mock private BackendServerRepository backendServerRepository;
    @Mock private BackendEligibilityEvaluator backendEligibilityEvaluator;
    @Mock private RoutingStrategyFactory routingStrategyFactory;
    @Mock private BackendStateTracker backendStateTracker;
    @Mock private TelemetryCollectorService telemetryCollectorService;

    private HttpReverseProxyService proxyService;
    private Website website;

    @BeforeEach
    void setUp() {
        proxyService = new HttpReverseProxyService(
                new com.smartlb.smartlb_ai.config.SmartLbProperties(),
                websiteRepository,
                routingPolicyRepository,
                backendServerRepository,
                backendEligibilityEvaluator,
                routingStrategyFactory,
                backendStateTracker,
                telemetryCollectorService
        );

        website = Website.builder()
                .id(1L)
                .domain("example.com")
                .build();
    }

    @Test
    @DisplayName("Missing routing policy falls back to ROUND_ROBIN")
    void testMissingPolicyFallsBackToRoundRobin() {
        when(routingPolicyRepository.findByWebsite(website)).thenReturn(Optional.empty());

        RoutingStrategy strategy = proxyService.resolveRoutingStrategy(website);
        assertThat(strategy).isEqualTo(RoutingStrategy.ROUND_ROBIN);
    }

    @Test
    @DisplayName("Disabled routing policy falls back to ROUND_ROBIN")
    void testDisabledPolicyFallsBackToRoundRobin() {
        RoutingPolicy disabledPolicy = RoutingPolicy.builder()
                .website(website)
                .strategy(RoutingStrategy.LEAST_CONNECTIONS)
                .enabled(false)
                .build();

        when(routingPolicyRepository.findByWebsite(website)).thenReturn(Optional.of(disabledPolicy));

        RoutingStrategy strategy = proxyService.resolveRoutingStrategy(website);
        assertThat(strategy).isEqualTo(RoutingStrategy.ROUND_ROBIN);
    }

    @Test
    @DisplayName("Policy with null strategy falls back to ROUND_ROBIN")
    void testNullStrategyFallsBackToRoundRobin() {
        RoutingPolicy nullStrategyPolicy = RoutingPolicy.builder()
                .website(website)
                .strategy(null)
                .enabled(true)
                .build();

        when(routingPolicyRepository.findByWebsite(website)).thenReturn(Optional.of(nullStrategyPolicy));

        RoutingStrategy strategy = proxyService.resolveRoutingStrategy(website);
        assertThat(strategy).isEqualTo(RoutingStrategy.ROUND_ROBIN);
    }

    @Test
    @DisplayName("Enabled LEAST_CONNECTIONS policy is respected")
    void testLeastConnectionsPolicyRespected() {
        RoutingPolicy policy = RoutingPolicy.builder()
                .website(website)
                .strategy(RoutingStrategy.LEAST_CONNECTIONS)
                .enabled(true)
                .build();

        when(routingPolicyRepository.findByWebsite(website)).thenReturn(Optional.of(policy));

        RoutingStrategy strategy = proxyService.resolveRoutingStrategy(website);
        assertThat(strategy).isEqualTo(RoutingStrategy.LEAST_CONNECTIONS);
    }

    @Test
    @DisplayName("Enabled WEIGHTED_ROUND_ROBIN policy is respected")
    void testWeightedRoundRobinPolicyRespected() {
        RoutingPolicy policy = RoutingPolicy.builder()
                .website(website)
                .strategy(RoutingStrategy.WEIGHTED_ROUND_ROBIN)
                .enabled(true)
                .build();

        when(routingPolicyRepository.findByWebsite(website)).thenReturn(Optional.of(policy));

        RoutingStrategy strategy = proxyService.resolveRoutingStrategy(website);
        assertThat(strategy).isEqualTo(RoutingStrategy.WEIGHTED_ROUND_ROBIN);
    }

    @Test
    @DisplayName("Enabled ROUND_ROBIN policy is respected")
    void testRoundRobinPolicyRespected() {
        RoutingPolicy policy = RoutingPolicy.builder()
                .website(website)
                .strategy(RoutingStrategy.ROUND_ROBIN)
                .enabled(true)
                .build();

        when(routingPolicyRepository.findByWebsite(website)).thenReturn(Optional.of(policy));

        RoutingStrategy strategy = proxyService.resolveRoutingStrategy(website);
        assertThat(strategy).isEqualTo(RoutingStrategy.ROUND_ROBIN);
    }
}
