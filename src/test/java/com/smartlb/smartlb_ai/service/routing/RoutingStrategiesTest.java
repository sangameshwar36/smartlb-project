package com.smartlb.smartlb_ai.service.routing;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Routing Strategies Unit Tests")
class RoutingStrategiesTest {

    private RoundRobinStrategyHandler roundRobinHandler;
    private WeightedRoundRobinStrategyHandler weightedRoundRobinHandler;
    private LeastConnectionsStrategyHandler leastConnectionsHandler;
    private BackendStateTracker stateTracker;

    private BackendServer server1;
    private BackendServer server2;
    private BackendServer server3;

    @BeforeEach
    void setUp() {
        roundRobinHandler = new RoundRobinStrategyHandler();
        weightedRoundRobinHandler = new WeightedRoundRobinStrategyHandler();
        stateTracker = new BackendStateTracker();
        leastConnectionsHandler = new LeastConnectionsStrategyHandler(stateTracker);

        server1 = BackendServer.builder().id(1L).name("server-1").host("127.0.0.1").port(8001).weight(1).enabled(true).healthStatus(HealthStatus.HEALTHY).build();
        server2 = BackendServer.builder().id(2L).name("server-2").host("127.0.0.1").port(8002).weight(2).enabled(true).healthStatus(HealthStatus.HEALTHY).build();
        server3 = BackendServer.builder().id(3L).name("server-3").host("127.0.0.1").port(8003).weight(3).enabled(true).healthStatus(HealthStatus.HEALTHY).build();
    }

    @Test
    @DisplayName("Round Robin cycles uniformly through eligible servers")
    void testRoundRobinDistribution() {
        List<BackendServer> servers = List.of(server1, server2, server3);
        Long websiteId = 100L;

        BackendServer first = roundRobinHandler.selectBackend(websiteId, servers);
        BackendServer second = roundRobinHandler.selectBackend(websiteId, servers);
        BackendServer third = roundRobinHandler.selectBackend(websiteId, servers);
        BackendServer fourth = roundRobinHandler.selectBackend(websiteId, servers);

        assertThat(first.getId()).isEqualTo(1L);
        assertThat(second.getId()).isEqualTo(2L);
        assertThat(third.getId()).isEqualTo(3L);
        assertThat(fourth.getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("Weighted Round Robin respects configured weights")
    void testWeightedRoundRobinDistribution() {
        // server1: weight 1, server2: weight 2 -> total 3 in cycle (server1 once, server2 twice)
        List<BackendServer> servers = List.of(server1, server2);
        Long websiteId = 200L;

        int s1Count = 0;
        int s2Count = 0;

        for (int i = 0; i < 30; i++) {
            BackendServer selected = weightedRoundRobinHandler.selectBackend(websiteId, servers);
            if (selected.getId().equals(1L)) {
                s1Count++;
            } else if (selected.getId().equals(2L)) {
                s2Count++;
            }
        }

        assertThat(s1Count).isEqualTo(10);
        assertThat(s2Count).isEqualTo(20);
    }

    @Test
    @DisplayName("Least Connections selects backend with minimal active requests")
    void testLeastConnectionsSelection() {
        List<BackendServer> servers = List.of(server1, server2, server3);
        Long websiteId = 300L;

        // Initialize active request counts
        stateTracker.getOrCreate(server1).incrementActiveRequests();
        stateTracker.getOrCreate(server1).incrementActiveRequests(); // server1 = 2 active
        stateTracker.getOrCreate(server2).incrementActiveRequests(); // server2 = 1 active
        // server3 = 0 active

        BackendServer selected = leastConnectionsHandler.selectBackend(websiteId, servers);
        assertThat(selected.getId()).isEqualTo(3L);

        // Increment server3 to 1 active -> now server2 and server3 are tied at 1 active
        stateTracker.getOrCreate(server3).incrementActiveRequests();

        BackendServer tiePick1 = leastConnectionsHandler.selectBackend(websiteId, servers);
        BackendServer tiePick2 = leastConnectionsHandler.selectBackend(websiteId, servers);

        // Ties are broken in rotation between server2 and server3
        assertThat(tiePick1.getId()).isNotEqualTo(1L);
        assertThat(tiePick2.getId()).isNotEqualTo(1L);
        assertThat(List.of(tiePick1.getId(), tiePick2.getId())).containsExactlyInAnyOrder(2L, 3L);
    }

    @Test
    @DisplayName("RoutingStrategyFactory resolves correct handlers")
    void testStrategyFactory() {
        IntelligentRoutingStrategyHandler intelligentHandler =
            new IntelligentRoutingStrategyHandler(
                org.mockito.Mockito.mock(com.smartlb.smartlb_ai.service.telemetry.BackendTelemetryService.class),
                org.mockito.Mockito.mock(com.smartlb.smartlb_ai.service.ml.WorkloadPredictionService.class),
                new com.smartlb.smartlb_ai.config.SmartLbProperties()
            );

        RoutingStrategyFactory factory = new RoutingStrategyFactory(
            List.of(roundRobinHandler, weightedRoundRobinHandler, leastConnectionsHandler, intelligentHandler)
        );

        assertThat(factory.getHandler(RoutingStrategy.ROUND_ROBIN)).isSameAs(roundRobinHandler);
        assertThat(factory.getHandler(RoutingStrategy.WEIGHTED_ROUND_ROBIN)).isSameAs(weightedRoundRobinHandler);
        assertThat(factory.getHandler(RoutingStrategy.LEAST_CONNECTIONS)).isSameAs(leastConnectionsHandler);
        assertThat(factory.getHandler(RoutingStrategy.INTELLIGENT)).isSameAs(intelligentHandler);
        assertThat(factory.getHandler(null)).isSameAs(roundRobinHandler);
    }
}
