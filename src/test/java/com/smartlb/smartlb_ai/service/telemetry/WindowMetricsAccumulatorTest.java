package com.smartlb.smartlb_ai.service.telemetry;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Window Metrics Accumulator Unit Tests")
class WindowMetricsAccumulatorTest {

    @Test
    @DisplayName("Accumulates requests, latencies, and calculates percentiles accurately")
    void testAccumulatorCalculations() {
        WindowMetricsAccumulator accumulator = new WindowMetricsAccumulator(1L, 10L, 100L);

        // Record 10 requests with varying latencies
        for (int i = 1; i <= 10; i++) {
            accumulator.record(RequestTelemetryEvent.builder()
                .tenantId(1L)
                .websiteId(10L)
                .backendId(100L)
                .httpMethod("GET")
                .statusCode(i == 9 ? 500 : (i == 10 ? 404 : 200))
                .latencyMs(i * 10L) // 10, 20, 30, ..., 100
                .success(i <= 8)
                .timeout(i == 9)
                .connectionFailure(false)
                .timestamp(Instant.now())
                .build());
        }

        assertThat(accumulator.getTotalRequests().get()).isEqualTo(10);
        assertThat(accumulator.getSuccessfulRequests().get()).isEqualTo(8);
        assertThat(accumulator.getError4xxCount().get()).isEqualTo(1);
        assertThat(accumulator.getError5xxCount().get()).isEqualTo(1);
        assertThat(accumulator.getTimeoutCount().get()).isEqualTo(1);
        assertThat(accumulator.getConnectionFailureCount().get()).isEqualTo(0);
        assertThat(accumulator.getLatencySumMs().get()).isEqualTo(550L); // sum(10..100) = 550

        List<Long> sorted = accumulator.getSortedLatencies();
        assertThat(sorted).containsExactly(10L, 20L, 30L, 40L, 50L, 60L, 70L, 80L, 90L, 100L);

        double p50 = WindowMetricsAccumulator.calculatePercentile(sorted, 50.0);
        double p95 = WindowMetricsAccumulator.calculatePercentile(sorted, 95.0);
        double p99 = WindowMetricsAccumulator.calculatePercentile(sorted, 99.0);

        assertThat(p50).isEqualTo(50.0);
        assertThat(p95).isEqualTo(100.0);
        assertThat(p99).isEqualTo(100.0);
    }

    @Test
    @DisplayName("Empty accumulator returns safe default values")
    void testEmptyAccumulator() {
        WindowMetricsAccumulator accumulator = new WindowMetricsAccumulator(1L, 10L, 100L);
        List<Long> sorted = accumulator.getSortedLatencies();
        assertThat(WindowMetricsAccumulator.calculatePercentile(sorted, 50.0)).isEqualTo(0.0);
    }
}
