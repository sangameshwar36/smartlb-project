package com.smartlb.smartlb_ai.service.telemetry;

import com.smartlb.smartlb_ai.entity.TelemetryAggregate;

import java.time.Instant;
import java.util.*;

/**
 * Deterministic mathematical calculation utility for metrics, composite percentiles,
 * interval merging, and SLA error budgets.
 */
public final class MetricsCalculationHelper {

    private MetricsCalculationHelper() {}

    public record PercentileResult(
        double p50,
        double p90,
        double p95,
        double p99,
        long max
    ) {}

    /**
     * Merge overlapping or contiguous time intervals to prevent double-counting downtime.
     */
    public static List<TimeInterval> mergeIntervals(List<TimeInterval> intervals) {
        if (intervals == null || intervals.isEmpty()) {
            return Collections.emptyList();
        }

        List<TimeInterval> sorted = new ArrayList<>(intervals.stream()
            .filter(i -> i != null && i.start() != null && i.end() != null && !i.start().equals(i.end()))
            .sorted(Comparator.comparing(TimeInterval::start))
            .toList());

        if (sorted.isEmpty()) {
            return Collections.emptyList();
        }

        List<TimeInterval> merged = new ArrayList<>();
        TimeInterval current = sorted.get(0);

        for (int i = 1; i < sorted.size(); i++) {
            TimeInterval next = sorted.get(i);
            if (current.overlapsOrAbuts(next)) {
                current = current.merge(next);
            } else {
                merged.add(current);
                current = next;
            }
        }
        merged.add(current);
        return merged;
    }

    /**
     * Calculate total duration in seconds of a list of intervals after merging overlaps.
     */
    public static long calculateTotalMergedDurationSeconds(List<TimeInterval> intervals) {
        List<TimeInterval> merged = mergeIntervals(intervals);
        long total = 0L;
        for (TimeInterval interval : merged) {
            total += interval.getDurationSeconds();
        }
        return total;
    }

    /**
     * Calculate exact percentile from a sorted list of raw latency samples.
     */
    public static double calculatePercentileFromSortedSamples(List<Long> sorted, double percentile) {
        if (sorted == null || sorted.isEmpty()) {
            return 0.0;
        }
        if (sorted.size() == 1) {
            return sorted.get(0);
        }
        int index = (int) Math.ceil((percentile / 100.0) * sorted.size()) - 1;
        index = Math.max(0, Math.min(index, sorted.size() - 1));
        return sorted.get(index);
    }

    /**
     * Calculate composite percentiles from multiple historical TelemetryAggregate windows
     * without averaging percentiles.
     * Uses a weighted quantile bin reconstruction approach.
     */
    public static PercentileResult calculatePercentilesFromAggregates(List<TelemetryAggregate> aggregates) {
        if (aggregates == null || aggregates.isEmpty()) {
            return new PercentileResult(0.0, 0.0, 0.0, 0.0, 0L);
        }

        long totalObservedRequests = 0L;
        long overallMax = 0L;

        // Collect weighted points: (latency, weight)
        List<Map.Entry<Double, Long>> weightedPoints = new ArrayList<>();

        for (TelemetryAggregate agg : aggregates) {
            long count = agg.getTotalRequests();
            if (count <= 0) {
                continue;
            }
            totalObservedRequests += count;
            if (agg.getMaxLatencyMs() > overallMax) {
                overallMax = agg.getMaxLatencyMs();
            }

            // Segment requests according to recorded quantiles:
            // 50% up to p50, 45% between p50 and p95, 4% between p95 and p99, 1% between p99 and max
            long countP50 = Math.max(1L, Math.round(count * 0.50));
            long countP95 = Math.max(1L, Math.round(count * 0.45));
            long countP99 = Math.max(1L, Math.round(count * 0.04));
            long countMax = Math.max(1L, count - (countP50 + countP95 + countP99));

            weightedPoints.add(Map.entry(agg.getP50LatencyMs(), countP50));
            weightedPoints.add(Map.entry(agg.getP95LatencyMs(), countP95));
            weightedPoints.add(Map.entry(agg.getP99LatencyMs(), countP99));
            weightedPoints.add(Map.entry((double) agg.getMaxLatencyMs(), countMax));
        }

        if (totalObservedRequests == 0 || weightedPoints.isEmpty()) {
            return new PercentileResult(0.0, 0.0, 0.0, 0.0, 0L);
        }

        weightedPoints.sort(Comparator.comparing(Map.Entry::getKey));

        double p50 = resolveWeightedQuantile(weightedPoints, totalObservedRequests, 0.50);
        double p90 = resolveWeightedQuantile(weightedPoints, totalObservedRequests, 0.90);
        double p95 = resolveWeightedQuantile(weightedPoints, totalObservedRequests, 0.95);
        double p99 = resolveWeightedQuantile(weightedPoints, totalObservedRequests, 0.99);

        return new PercentileResult(
            round2(p50),
            round2(p90),
            round2(p95),
            round2(p99),
            overallMax
        );
    }

    private static double resolveWeightedQuantile(List<Map.Entry<Double, Long>> points, long totalWeight, double quantile) {
        long targetWeight = Math.max(1L, Math.round(totalWeight * quantile));
        long cumulative = 0L;

        for (Map.Entry<Double, Long> entry : points) {
            cumulative += entry.getValue();
            if (cumulative >= targetWeight) {
                return entry.getKey();
            }
        }
        return points.get(points.size() - 1).getKey();
    }

    /**
     * Compute uptime availability percentage bounded between 0.0 and 100.0%.
     */
    public static double calculateAvailability(long totalSeconds, long downtimeSeconds) {
        if (totalSeconds <= 0) {
            return 100.0;
        }
        long clampedDowntime = Math.min(totalSeconds, Math.max(0, downtimeSeconds));
        double uptimeSec = (double) (totalSeconds - clampedDowntime);
        double pct = (uptimeSec / (double) totalSeconds) * 100.0;
        return round2(Math.max(0.0, Math.min(100.0, pct)));
    }

    /**
     * Calculate remaining error budget percentage:
     * e.g. target 99.9% => allowed error budget = 0.1%
     * If actual availability is 99.95%, error is 0.05% => remaining error budget is 50.0%.
     */
    public static double calculateRemainingErrorBudget(double targetAvailabilityPct, double actualAvailabilityPct) {
        double allowedError = 100.0 - targetAvailabilityPct;
        if (allowedError <= 0.0) {
            return 0.0;
        }
        double actualError = Math.max(0.0, 100.0 - actualAvailabilityPct);
        double remaining = ((allowedError - actualError) / allowedError) * 100.0;
        return round2(Math.max(0.0, Math.min(100.0, remaining)));
    }

    public static double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }
}

