package com.smartlb.smartlb_ai.benchmark;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.service.routing.RoutingStrategyFactory;
import com.smartlb.smartlb_ai.service.routing.RoutingStrategyHandler;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Phase 5.15 — Enterprise Load Balancing Algorithm Performance Benchmark")
class LoadBalancerAlgorithmBenchmarkTest {

    @Autowired
    private RoutingStrategyFactory routingStrategyFactory;

    @Autowired
    private BackendStateTracker backendStateTracker;

    private List<BackendServer> serverPool;

    @BeforeEach
    void setupBenchmarkPool() {
        BackendServer s1 = BackendServer.builder().id(1L).name("srv-alpha").host("10.0.1.1").port(8080).weight(100).healthStatus(HealthStatus.HEALTHY).enabled(true).build();
        BackendServer s2 = BackendServer.builder().id(2L).name("srv-beta").host("10.0.1.2").port(8080).weight(200).healthStatus(HealthStatus.HEALTHY).enabled(true).build();
        BackendServer s3 = BackendServer.builder().id(3L).name("srv-gamma").host("10.0.1.3").port(8080).weight(300).healthStatus(HealthStatus.HEALTHY).enabled(true).build();
        BackendServer s4 = BackendServer.builder().id(4L).name("srv-delta").host("10.0.1.4").port(8080).weight(100).healthStatus(HealthStatus.HEALTHY).enabled(true).build();
        BackendServer s5 = BackendServer.builder().id(5L).name("srv-epsilon").host("10.0.1.5").port(8080).weight(100).healthStatus(HealthStatus.HEALTHY).enabled(true).build();

        serverPool = List.of(s1, s2, s3, s4, s5);

        for (BackendServer s : serverPool) {
            backendStateTracker.getOrCreate(s);
        }

        // Set realistic active connection variations
        backendStateTracker.incrementActiveRequests(1L);
        backendStateTracker.incrementActiveRequests(4L);
        backendStateTracker.incrementActiveRequests(4L);
        backendStateTracker.incrementActiveRequests(4L);
    }

    private static double percentile(List<Long> sortedValues, double p) {
        if (sortedValues.isEmpty()) return 0.0;
        int idx = (int) Math.ceil(p / 100.0 * sortedValues.size()) - 1;
        return sortedValues.get(Math.max(0, Math.min(idx, sortedValues.size() - 1))) / 1000.0; // convert ns to µs
    }

    @Test
    void benchmarkAndCompareAllRoutingStrategies() {
        int iterations = 5000;
        Long websiteId = 42L;

        List<RoutingStrategy> strategies = List.of(
            RoutingStrategy.ROUND_ROBIN,
            RoutingStrategy.LEAST_CONNECTIONS,
            RoutingStrategy.WEIGHTED_ROUND_ROBIN,
            RoutingStrategy.INTELLIGENT
        );

        System.out.println("\n=========================================================================================================");
        System.out.println("SMARTLB-AI ENTERPRISE LOAD BALANCING ALGORITHM BENCHMARK (" + iterations + " iterations per strategy)");
        System.out.println("Environment: Apple Silicon / OpenJDK 21 / Spring Boot In-Memory Isolated Test Suite");
        System.out.println("=========================================================================================================");
        System.out.printf("%-24s | %-12s | %-10s | %-10s | %-10s | %-10s | %-12s%n",
            "Strategy", "Throughput", "P50 (µs)", "P90 (µs)", "P95 (µs)", "P99 (µs)", "Success Rate");
        System.out.println("---------------------------------------------------------------------------------------------------------");

        for (RoutingStrategy strategy : strategies) {
            RoutingStrategyHandler handler = routingStrategyFactory.getHandler(strategy);
            assertThat(handler).isNotNull();

            // Warm up JIT
            for (int i = 0; i < 500; i++) {
                handler.selectBackend(websiteId, serverPool);
            }

            List<Long> latenciesNs = new ArrayList<>(iterations);
            Map<Long, Integer> distribution = new HashMap<>();
            int successCount = 0;

            long startWall = System.nanoTime();
            for (int i = 0; i < iterations; i++) {
                long t0 = System.nanoTime();
                BackendServer selected = handler.selectBackend(websiteId, serverPool);
                long t1 = System.nanoTime();

                latenciesNs.add(t1 - t0);
                if (selected != null) {
                    successCount++;
                    distribution.merge(selected.getId(), 1, Integer::sum);
                }
            }
            long endWall = System.nanoTime();

            double totalSeconds = (endWall - startWall) / 1_000_000_000.0;
            double throughputRps = iterations / totalSeconds;

            Collections.sort(latenciesNs);
            double p50 = percentile(latenciesNs, 50.0);
            double p90 = percentile(latenciesNs, 90.0);
            double p95 = percentile(latenciesNs, 95.0);
            double p99 = percentile(latenciesNs, 99.0);
            double successRate = (successCount / (double) iterations) * 100.0;

            System.out.printf("%-24s | %10.1f rps | %8.2f µs | %8.2f µs | %8.2f µs | %8.2f µs | %10.1f%%%n",
                strategy.name(), throughputRps, p50, p90, p95, p99, successRate);

            assertThat(successCount).isEqualTo(iterations);
            assertThat(distribution).isNotEmpty();
        }

        System.out.println("=========================================================================================================\n");
    }
}

