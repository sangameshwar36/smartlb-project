package com.smartlb.smartlb_ai.resilience;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.CircuitBreakerState;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.service.routing.BackendEligibilityEvaluator;
import com.smartlb.smartlb_ai.service.routing.RoutingStrategyFactory;
import com.smartlb.smartlb_ai.service.routing.RoutingStrategyHandler;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Phase 5.15 — System Resilience and Failure Handling Integration Tests")
class SystemResilienceAndFailureIntegrationTest {

    @Autowired
    private BackendEligibilityEvaluator eligibilityEvaluator;

    @Autowired
    private RoutingStrategyFactory routingStrategyFactory;

    @Autowired
    private BackendStateTracker backendStateTracker;

    @Autowired
    private SmartLbProperties properties;

    @Test
    void testAllBackendsUnhealthyFilteredOutSafely() {
        BackendServer server1 = BackendServer.builder()
            .id(901L)
            .host("10.0.99.1")
            .port(8080)
            .healthStatus(HealthStatus.UNHEALTHY)
            .enabled(true)
            .build();

        BackendServer server2 = BackendServer.builder()
            .id(902L)
            .host("10.0.99.2")
            .port(8080)
            .healthStatus(HealthStatus.UNHEALTHY)
            .enabled(true)
            .build();

        List<BackendServer> candidates = List.of(server1, server2);
        List<BackendServer> eligible = eligibilityEvaluator.filterEligibleServers(candidates);

        // No servers should be eligible when all are unhealthy
        assertThat(eligible).isEmpty();
    }

    @Test
    void testIntelligentRoutingSafeFallbackWhenMlServiceUnavailable() {
        // Prepare 2 healthy servers
        BackendServer srv1 = BackendServer.builder()
            .id(10L)
            .host("10.0.10.1")
            .port(8080)
            .weight(100)
            .healthStatus(HealthStatus.HEALTHY)
            .enabled(true)
            .build();

        BackendServer srv2 = BackendServer.builder()
            .id(20L)
            .host("10.0.10.2")
            .port(8080)
            .weight(100)
            .healthStatus(HealthStatus.HEALTHY)
            .enabled(true)
            .build();

        RoutingStrategyHandler handler = routingStrategyFactory.getHandler(RoutingStrategy.INTELLIGENT);
        assertThat(handler).isNotNull();

        // When websiteId is simulated with no ML predictions available, it must not crash or throw
        BackendServer selected = handler.selectBackend(99999L, List.of(srv1, srv2));
        assertThat(selected).isNotNull();
        assertThat(selected).isIn(srv1, srv2);
    }

    @Test
    void testCircuitBreakerTripsAndProtectsCascadingFailure() {
        BackendServer unstableServer = BackendServer.builder()
            .id(888L)
            .host("10.0.88.8")
            .port(8080)
            .healthStatus(HealthStatus.HEALTHY)
            .enabled(true)
            .build();

        backendStateTracker.getOrCreate(unstableServer);
        assertThat(backendStateTracker.getCircuitBreakerState(unstableServer)).isEqualTo(CircuitBreakerState.CLOSED);
        assertThat(backendStateTracker.isCircuitBreakerEligible(unstableServer)).isTrue();

        // Simulate 3 consecutive proxy connection failures
        int threshold = 3;
        int openDurationSec = 10;
        backendStateTracker.recordProxyFailure(888L, threshold, openDurationSec);
        backendStateTracker.recordProxyFailure(888L, threshold, openDurationSec);
        backendStateTracker.recordProxyFailure(888L, threshold, openDurationSec);

        // Circuit breaker must trip to OPEN and mark backend ineligible
        assertThat(backendStateTracker.getCircuitBreakerState(unstableServer)).isEqualTo(CircuitBreakerState.OPEN);
        assertThat(backendStateTracker.isCircuitBreakerEligible(unstableServer)).isFalse();

        // Filter eligible backends must now exclude this unstable server
        List<BackendServer> eligible = eligibilityEvaluator.filterEligibleServers(List.of(unstableServer));
        assertThat(eligible).doesNotContain(unstableServer);
    }

    @Test
    void testEmptyPoolReturnsNullSafelyWithoutException() {
        RoutingStrategyHandler handler = routingStrategyFactory.getHandler(RoutingStrategy.ROUND_ROBIN);
        BackendServer server = handler.selectBackend(1L, Collections.emptyList());
        assertThat(server).isNull();
    }
}
