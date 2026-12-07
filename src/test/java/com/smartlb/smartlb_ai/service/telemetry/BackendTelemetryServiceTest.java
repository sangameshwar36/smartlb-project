package com.smartlb.smartlb_ai.service.telemetry;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
@DisplayName("BackendTelemetryService Unit Tests")
class BackendTelemetryServiceTest {

    private SmartLbProperties properties;
    private BackendStateTracker stateTracker;
    private TelemetryCollectorService telemetryCollectorService;
    @Mock private TelemetryAggregateRepository telemetryAggregateRepository;
    @Mock private WebsiteRepository websiteRepository;

    private BackendTelemetryService telemetryService;

    private Tenant tenant1;
    private Tenant tenant2;
    private Website website1;
    private Website website2;
    private BackendServer server1;
    private BackendServer server2;

    @BeforeEach
    void setUp() {
        properties = new SmartLbProperties();
        properties.getTelemetry().setEnabled(true);
        properties.getIntelligentRouting().setMaxStalenessSeconds(60);

        stateTracker = new BackendStateTracker();
        telemetryCollectorService = new TelemetryCollectorService(properties, telemetryAggregateRepository);
        telemetryService = new BackendTelemetryService(properties, stateTracker, telemetryCollectorService, websiteRepository);

        tenant1 = Tenant.builder().id(10L).name("Tenant 1").slug("tenant-1").build();
        tenant2 = Tenant.builder().id(20L).name("Tenant 2").slug("tenant-2").build();

        website1 = Website.builder().id(100L).tenant(tenant1).name("Site 1").domain("site1.com").build();
        website2 = Website.builder().id(200L).tenant(tenant2).name("Site 2").domain("site2.com").build();

        server1 = BackendServer.builder().id(1001L).website(website1).name("server-1").host("10.0.0.1").port(8080).weight(1).enabled(true).healthStatus(HealthStatus.HEALTHY).build();
        server2 = BackendServer.builder().id(1002L).website(website1).name("server-2").host("10.0.0.2").port(8080).weight(1).enabled(true).healthStatus(HealthStatus.HEALTHY).build();
    }

    @Test
    @DisplayName("Returns unavailable snapshot when no telemetry has been recorded")
    void testUnavailableTelemetry() {
        BackendTelemetrySnapshot snapshot = telemetryService.getSnapshot(website1.getId(), server1);

        assertThat(snapshot.backendId()).isEqualTo(server1.getId());
        assertThat(snapshot.activeRequests()).isEqualTo(0);
        assertThat(snapshot.avgLatencyMs()).isNull();
        assertThat(snapshot.errorRatePercent()).isNull();
        assertThat(snapshot.available()).isFalse();
        assertThat(snapshot.hasReliableMetrics()).isFalse();
    }

    @Test
    @DisplayName("Aggregates real-time metrics and live active connections from accumulator")
    void testActiveAccumulatorMetrics() {
        stateTracker.getOrCreate(server1);
        stateTracker.incrementActiveRequests(server1.getId());
        stateTracker.incrementActiveRequests(server1.getId()); // 2 active

        // Record 10 requests: 8 successful at 50ms, 2 errors (500) at 100ms
        for (int i = 0; i < 8; i++) {
            telemetryCollectorService.recordRequest(RequestTelemetryEvent.builder()
                .tenantId(tenant1.getId())
                .websiteId(website1.getId())
                .backendId(server1.getId())
                .statusCode(200)
                .latencyMs(50)
                .success(true)
                .timestamp(Instant.now())
                .build());
        }
        for (int i = 0; i < 2; i++) {
            telemetryCollectorService.recordRequest(RequestTelemetryEvent.builder()
                .tenantId(tenant1.getId())
                .websiteId(website1.getId())
                .backendId(server1.getId())
                .statusCode(500)
                .latencyMs(100)
                .success(false)
                .timestamp(Instant.now())
                .build());
        }

        BackendTelemetrySnapshot snapshot = telemetryService.getSnapshot(website1.getId(), server1);

        assertThat(snapshot.backendId()).isEqualTo(server1.getId());
        assertThat(snapshot.activeRequests()).isEqualTo(2);
        assertThat(snapshot.totalRequestsRecorded()).isEqualTo(10L);
        // Average latency: (8 * 50 + 2 * 100) / 10 = 600 / 10 = 60.0ms
        assertThat(snapshot.avgLatencyMs()).isEqualTo(60.0);
        // Error rate: 2 errors / 10 total = 20.0%
        assertThat(snapshot.errorRatePercent()).isEqualTo(20.0);
        assertThat(snapshot.available()).isTrue();
        assertThat(snapshot.stale()).isFalse();
        assertThat(snapshot.hasReliableMetrics()).isTrue();
    }

    @Test
    @DisplayName("Preserves strict tenant isolation across different tenants")
    void testTenantIsolation() {
        // Record telemetry for Tenant 1
        telemetryCollectorService.recordRequest(RequestTelemetryEvent.builder()
            .tenantId(tenant1.getId())
            .websiteId(website1.getId())
            .backendId(server1.getId())
            .statusCode(200)
            .latencyMs(30)
            .success(true)
            .timestamp(Instant.now())
            .build());

        // Querying for Tenant 2 with the same website/backend must NOT return Tenant 1's telemetry
        BackendTelemetrySnapshot tenant2Snapshot =
            telemetryService.getSnapshot(tenant2.getId(), website1.getId(), server1.getId());

        assertThat(tenant2Snapshot.available()).isFalse();
        assertThat(tenant2Snapshot.avgLatencyMs()).isNull();

        // Querying for Tenant 1 returns available metrics
        BackendTelemetrySnapshot tenant1Snapshot =
            telemetryService.getSnapshot(tenant1.getId(), website1.getId(), server1.getId());

        assertThat(tenant1Snapshot.available()).isTrue();
        assertThat(tenant1Snapshot.avgLatencyMs()).isEqualTo(30.0);
    }

    @Test
    @DisplayName("Concurrent recording and snapshot generation is thread-safe")
    void testConcurrentAccess() throws Exception {
        int threads = 8;
        int requestsPerThread = 100;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(threads);

        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    for (int j = 0; j < requestsPerThread; j++) {
                        telemetryCollectorService.recordRequest(RequestTelemetryEvent.builder()
                            .tenantId(tenant1.getId())
                            .websiteId(website1.getId())
                            .backendId(server1.getId())
                            .statusCode(200)
                            .latencyMs(25)
                            .success(true)
                            .timestamp(Instant.now())
                            .build());

                        telemetryService.getSnapshot(website1.getId(), server1);
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        executor.shutdown();

        BackendTelemetrySnapshot finalSnapshot = telemetryService.getSnapshot(website1.getId(), server1);
        assertThat(finalSnapshot.totalRequestsRecorded()).isEqualTo((long) threads * requestsPerThread);
        assertThat(finalSnapshot.avgLatencyMs()).isEqualTo(25.0);
        assertThat(finalSnapshot.errorRatePercent()).isEqualTo(0.0);
    }
}
