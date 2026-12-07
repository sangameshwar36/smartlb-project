package com.smartlb.smartlb_ai.service.routing;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionResponse;
import com.smartlb.smartlb_ai.service.ml.WorkloadPredictionService;
import com.smartlb.smartlb_ai.service.telemetry.BackendTelemetryService;
import com.smartlb.smartlb_ai.service.telemetry.BackendTelemetrySnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("IntelligentRoutingStrategyHandler Unit Tests")
class IntelligentRoutingStrategyHandlerTest {

    private SmartLbProperties properties;
    @Mock private BackendTelemetryService telemetryService;
    @Mock private WorkloadPredictionService workloadPredictionService;

    private IntelligentRoutingStrategyHandler handler;

    private Tenant tenant;
    private Website website;
    private BackendServer server1;
    private BackendServer server2;
    private BackendServer server3;

    @BeforeEach
    void setUp() {
        properties = new SmartLbProperties();
        properties.getIntelligentRouting().setWeightActiveRequests(0.30);
        properties.getIntelligentRouting().setWeightLatency(0.35);
        properties.getIntelligentRouting().setWeightErrorRate(0.35);
        properties.getMl().setEnabled(true);
        properties.getMl().setSurgeThresholdRps(20.0);
        properties.getMl().setSurgeWeightActiveRequests(0.50);
        properties.getMl().setSurgeWeightLatency(0.25);
        properties.getMl().setSurgeWeightErrorRate(0.25);

        handler = new IntelligentRoutingStrategyHandler(telemetryService, workloadPredictionService, properties);

        tenant = Tenant.builder().id(1L).name("Acme").slug("acme").build();
        website = Website.builder().id(10L).tenant(tenant).name("Site").domain("site.com").build();

        server1 = BackendServer.builder().id(101L).website(website).name("srv-1").host("10.0.0.1").port(8080).weight(1).enabled(true).healthStatus(HealthStatus.HEALTHY).build();
        server2 = BackendServer.builder().id(102L).website(website).name("srv-2").host("10.0.0.2").port(8080).weight(1).enabled(true).healthStatus(HealthStatus.HEALTHY).build();
        server3 = BackendServer.builder().id(103L).website(website).name("srv-3").host("10.0.0.3").port(8080).weight(1).enabled(true).healthStatus(HealthStatus.HEALTHY).build();
    }

    @Test
    @DisplayName("Strategy handler reports INTELLIGENT")
    void testStrategy() {
        assertThat(handler.getStrategy()).isEqualTo(RoutingStrategy.INTELLIGENT);
    }

    @Test
    @DisplayName("Returns null for empty or null eligible servers list")
    void testEmptyList() {
        assertThat(handler.selectBackend(10L, null)).isNull();
        assertThat(handler.selectBackend(10L, List.of())).isNull();
    }

    @Test
    @DisplayName("Returns the single server immediately when only one is eligible")
    void testSingleServer() {
        BackendServer selected = handler.selectBackend(10L, List.of(server1));
        assertThat(selected).isEqualTo(server1);
    }

    @Test
    @DisplayName("Degraded latency penalizes backend and selects lower-latency peer")
    void testDegradedLatencyPenalization() {
        List<BackendServer> servers = List.of(server1, server2);

        // Server 1: 0 active, 25ms latency, 0% errors (healthy and fast)
        BackendTelemetrySnapshot snap1 = new BackendTelemetrySnapshot(
            101L, 0, 25.0, 30.0, 0.0, 100L, Instant.now(), true, false
        );

        // Server 2: 0 active, 250ms latency, 0% errors (severely degraded latency)
        BackendTelemetrySnapshot snap2 = new BackendTelemetrySnapshot(
            102L, 0, 250.0, 300.0, 0.0, 100L, Instant.now(), true, false
        );

        when(telemetryService.getSnapshots(10L, servers)).thenReturn(List.of(snap1, snap2));

        BackendServer selected = handler.selectBackend(10L, servers);
        assertThat(selected.getId()).isEqualTo(101L);
    }

    @Test
    @DisplayName("Elevated error rate penalizes backend and selects reliable peer")
    void testElevatedErrorRatePenalization() {
        List<BackendServer> servers = List.of(server1, server2);

        // Server 1: 0 active, 30ms latency, 0% errors
        BackendTelemetrySnapshot snap1 = new BackendTelemetrySnapshot(
            101L, 0, 30.0, 35.0, 0.0, 100L, Instant.now(), true, false
        );

        // Server 2: 0 active, 30ms latency, 35% errors (elevated failure rate)
        BackendTelemetrySnapshot snap2 = new BackendTelemetrySnapshot(
            102L, 0, 30.0, 35.0, 35.0, 100L, Instant.now(), true, false
        );

        when(telemetryService.getSnapshots(10L, servers)).thenReturn(List.of(snap1, snap2));

        BackendServer selected = handler.selectBackend(10L, servers);
        assertThat(selected.getId()).isEqualTo(101L);
    }

    @Test
    @DisplayName("High active requests penalizes busy backend in favor of idle peer")
    void testActiveRequestsPenalization() {
        List<BackendServer> servers = List.of(server1, server2);

        // Server 1: 15 active requests, 30ms latency, 0% errors
        BackendTelemetrySnapshot snap1 = new BackendTelemetrySnapshot(
            101L, 15, 30.0, 35.0, 0.0, 100L, Instant.now(), true, false
        );

        // Server 2: 0 active requests, 30ms latency, 0% errors
        BackendTelemetrySnapshot snap2 = new BackendTelemetrySnapshot(
            102L, 0, 30.0, 35.0, 0.0, 100L, Instant.now(), true, false
        );

        when(telemetryService.getSnapshots(10L, servers)).thenReturn(List.of(snap1, snap2));

        BackendServer selected = handler.selectBackend(10L, servers);
        assertThat(selected.getId()).isEqualTo(102L);
    }

    @Test
    @DisplayName("Unmeasured backend safely receives traffic and ties are broken via round-robin")
    void testMissingTelemetryFallbackAndTieBreaking() {
        List<BackendServer> servers = List.of(server1, server2);

        // Both servers have unavailable telemetry (cold start)
        BackendTelemetrySnapshot snap1 = BackendTelemetrySnapshot.unavailable(101L, 0);
        BackendTelemetrySnapshot snap2 = BackendTelemetrySnapshot.unavailable(102L, 0);

        when(telemetryService.getSnapshots(10L, servers)).thenReturn(List.of(snap1, snap2));

        // Two consecutive selections should alternate between server1 and server2
        BackendServer first = handler.selectBackend(10L, servers);
        BackendServer second = handler.selectBackend(10L, servers);

        assertThat(first.getId()).isNotEqualTo(second.getId());
    }

    @Test
    @DisplayName("Deterministic score computation verifies lower score for superior backend")
    void testScoreComputation() {
        BackendTelemetrySnapshot superior = new BackendTelemetrySnapshot(
            101L, 0, 20.0, 25.0, 0.0, 50L, Instant.now(), true, false
        );

        BackendTelemetrySnapshot degraded = new BackendTelemetrySnapshot(
            102L, 5, 200.0, 250.0, 20.0, 50L, Instant.now(), true, false
        );

        double scoreSuperior = handler.calculateScore(superior, 10.0, 200.0);
        double scoreDegraded = handler.calculateScore(degraded, 10.0, 200.0);

        assertThat(scoreSuperior).isLessThan(scoreDegraded);
    }

    @Test
    @DisplayName("Predictive surge detection dynamically increases active connection penalty weight")
    void testPredictiveSurgeWeightAdaptation() {
        BackendTelemetrySnapshot snapshot = new BackendTelemetrySnapshot(
            101L, 4, 30.0, 35.0, 0.0, 100L, Instant.now(), true, false
        );

        // Standard calculation: wActive = 0.30
        double standardScore = handler.calculateScore(snapshot, 10.0, 200.0, false);

        // Surge calculation: wActive = 0.50
        double surgeScore = handler.calculateScore(snapshot, 10.0, 200.0, true);

        // Under surge, a backend with active requests receives higher penalty to spread concurrency
        assertThat(surgeScore).isGreaterThan(standardScore);
    }

    @Test
    @DisplayName("Workload prediction indicating upcoming surge is consumed during backend selection")
    void testSurgePredictedBackendSelection() {
        List<BackendServer> servers = List.of(server1, server2);

        // Server 1: 3 active requests, 20ms latency
        BackendTelemetrySnapshot snap1 = new BackendTelemetrySnapshot(
            101L, 3, 20.0, 25.0, 0.0, 100L, Instant.now(), true, false
        );

        // Server 2: 0 active requests, 35ms latency
        BackendTelemetrySnapshot snap2 = new BackendTelemetrySnapshot(
            102L, 0, 35.0, 40.0, 0.0, 100L, Instant.now(), true, false
        );

        when(telemetryService.getSnapshots(10L, servers)).thenReturn(List.of(snap1, snap2));

        // Mock a surge prediction
        WorkloadPredictionResponse surgePrediction = WorkloadPredictionResponse.builder()
            .tenantId(1L)
            .websiteId(10L)
            .predictedRequestRate(35.0) // Exceeds surgeThresholdRps of 20.0
            .surgeDetected(true)
            .predictedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(60))
            .modelVersion("1.0.0")
            .build();

        when(workloadPredictionService.getLatestPrediction(10L)).thenReturn(Optional.of(surgePrediction));

        // Under surge, Server 2 (0 active requests) is prioritized to prevent queue buildup on Server 1
        BackendServer selected = handler.selectBackend(10L, servers);
        assertThat(selected.getId()).isEqualTo(102L);
    }
}
