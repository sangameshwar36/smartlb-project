package com.smartlb.smartlb_ai.service.telemetry;

import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MetricsCalculationHelper Unit Tests")
class MetricsCalculationHelperTest {

    @Test
    @DisplayName("calculatePercentileFromSortedSamples calculates exact mathematical percentiles")
    void testPercentileFromSortedSamples() {
        List<Long> latencies = new ArrayList<>();
        for (long i = 1; i <= 100; i++) {
            latencies.add(i);
        }

        double p50 = MetricsCalculationHelper.calculatePercentileFromSortedSamples(latencies, 50.0);
        double p90 = MetricsCalculationHelper.calculatePercentileFromSortedSamples(latencies, 90.0);
        double p95 = MetricsCalculationHelper.calculatePercentileFromSortedSamples(latencies, 95.0);
        double p99 = MetricsCalculationHelper.calculatePercentileFromSortedSamples(latencies, 99.0);

        assertThat(p50).isEqualTo(50.0);
        assertThat(p90).isEqualTo(90.0);
        assertThat(p95).isEqualTo(95.0);
        assertThat(p99).isEqualTo(99.0);
    }

    @Test
    @DisplayName("calculatePercentilesFromAggregates computes composite percentiles from weighted windows without averaging")
    void testCompositePercentilesFromAggregates() {
        Instant now = Instant.now();

        // Window 1: 100 requests, p50=50, p95=100, p99=150, max=200
        TelemetryAggregate agg1 = TelemetryAggregate.builder()
            .totalRequests(100)
            .minLatencyMs(10)
            .p50LatencyMs(50.0)
            .p95LatencyMs(100.0)
            .p99LatencyMs(150.0)
            .maxLatencyMs(200)
            .windowStart(now.minusSeconds(20))
            .windowEnd(now.minusSeconds(10))
            .build();

        // Window 2: 100 requests, p50=60, p95=120, p99=180, max=250
        TelemetryAggregate agg2 = TelemetryAggregate.builder()
            .totalRequests(100)
            .minLatencyMs(15)
            .p50LatencyMs(60.0)
            .p95LatencyMs(120.0)
            .p99LatencyMs(180.0)
            .maxLatencyMs(250)
            .windowStart(now.minusSeconds(10))
            .windowEnd(now)
            .build();

        var result = MetricsCalculationHelper.calculatePercentilesFromAggregates(List.of(agg1, agg2));

        assertThat(result.p50()).isBetween(50.0, 60.0);
        assertThat(result.p95()).isBetween(100.0, 120.0);
        assertThat(result.p99()).isBetween(150.0, 180.0);
        assertThat(result.max()).isEqualTo(250L);
    }

    @Test
    @DisplayName("mergeIntervals merges overlapping and contiguous intervals to avoid double-counting downtime")
    void testMergeIntervals() {
        Instant t0 = Instant.parse("2026-11-13T10:00:00Z");
        Instant t1 = Instant.parse("2026-11-13T10:05:00Z");
        Instant t2 = Instant.parse("2026-11-13T10:08:00Z");
        Instant t3 = Instant.parse("2026-11-13T10:12:00Z");
        Instant t4 = Instant.parse("2026-11-13T10:20:00Z");
        Instant t5 = Instant.parse("2026-11-13T10:25:00Z");

        // Interval A: 10:00 - 10:08 (8 min = 480 sec)
        // Interval B: 10:05 - 10:12 (overlaps with A -> merged becomes 10:00 - 10:12 = 12 min = 720 sec)
        // Interval C: 10:20 - 10:25 (separate -> 5 min = 300 sec)
        List<TimeInterval> intervals = List.of(
            new TimeInterval(t0, t2),
            new TimeInterval(t1, t3),
            new TimeInterval(t4, t5)
        );

        List<TimeInterval> merged = MetricsCalculationHelper.mergeIntervals(intervals);

        assertThat(merged).hasSize(2);
        assertThat(merged.get(0).start()).isEqualTo(t0);
        assertThat(merged.get(0).end()).isEqualTo(t3);
        assertThat(merged.get(1).start()).isEqualTo(t4);
        assertThat(merged.get(1).end()).isEqualTo(t5);

        long totalSeconds = MetricsCalculationHelper.calculateTotalMergedDurationSeconds(intervals);
        // (12 minutes + 5 minutes) * 60 = 17 * 60 = 1020 seconds
        assertThat(totalSeconds).isEqualTo(1020L);
    }

    @Test
    @DisplayName("calculateAvailability computes exact uptime percentages")
    void testCalculateAvailability() {
        // 1000 total seconds, 10 seconds downtime => 99.0%
        double avail1 = MetricsCalculationHelper.calculateAvailability(1000, 10);
        assertThat(avail1).isEqualTo(99.0);

        // 86400 seconds (1 day), 86.4 seconds downtime => 99.9%
        double avail2 = MetricsCalculationHelper.calculateAvailability(86400, 86);
        assertThat(avail2).isEqualTo(99.9);

        // 0 seconds downtime => 100.0%
        double avail3 = MetricsCalculationHelper.calculateAvailability(3600, 0);
        assertThat(avail3).isEqualTo(100.0);

        // Downtime exceeds total => clamped to 0.0%
        double avail4 = MetricsCalculationHelper.calculateAvailability(100, 200);
        assertThat(avail4).isEqualTo(0.0);
    }

    @Test
    @DisplayName("calculateRemainingErrorBudget calculates remaining SLA error budget correctly")
    void testCalculateRemainingErrorBudget() {
        // Target 99.9% availability => allowed error budget = 0.1%
        // If actual availability is 99.95% => consumed error is 0.05% => 50% remaining
        double budget1 = MetricsCalculationHelper.calculateRemainingErrorBudget(99.9, 99.95);
        assertThat(budget1).isEqualTo(50.0);

        // If actual availability is exactly target 99.9% => 0% remaining
        double budget2 = MetricsCalculationHelper.calculateRemainingErrorBudget(99.9, 99.9);
        assertThat(budget2).isEqualTo(0.0);

        // If actual availability is 100.0% => 100% remaining
        double budget3 = MetricsCalculationHelper.calculateRemainingErrorBudget(99.9, 100.0);
        assertThat(budget3).isEqualTo(100.0);

        // If actual availability is 99.8% (breached) => 0.0% remaining
        double budget4 = MetricsCalculationHelper.calculateRemainingErrorBudget(99.9, 99.8);
        assertThat(budget4).isEqualTo(0.0);
    }
}

