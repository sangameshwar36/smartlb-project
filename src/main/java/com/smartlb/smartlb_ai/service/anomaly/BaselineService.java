package com.smartlb.smartlb_ai.service.anomaly;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Calculates rolling statistical baselines from historical aggregate windows.
 */
@Service
public class BaselineService {

    private final SmartLbProperties properties;
    private final TelemetryAggregateRepository telemetryAggregateRepository;

    public BaselineService(
        SmartLbProperties properties,
        TelemetryAggregateRepository telemetryAggregateRepository
    ) {
        this.properties = properties;
        this.telemetryAggregateRepository = telemetryAggregateRepository;
    }

    /**
     * Compute baseline for a website over the specified lookback duration (e.g. past 1 hour).
     */
    public TelemetryBaseline computeWebsiteBaseline(Long tenantId, Long websiteId, Duration lookback) {
        if (tenantId == null || websiteId == null) {
            return TelemetryBaseline.insufficient();
        }

        Instant end = Instant.now();
        Instant start = end.minus(lookback);

        List<TelemetryAggregate> aggregates = telemetryAggregateRepository
            .findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(tenantId, websiteId, start, end);

        int minSamples = properties.getAnomaly().getBaselineMinSamples();
        if (aggregates.size() < minSamples) {
            return TelemetryBaseline.insufficient();
        }

        double sumRps = 0.0;
        double sumLatency = 0.0;
        double sumErrors = 0.0;
        long totalRequests = 0;

        for (TelemetryAggregate agg : aggregates) {
            long durationSec = Math.max(1, Duration.between(agg.getWindowStart(), agg.getWindowEnd()).getSeconds());
            double rps = (double) agg.getTotalRequests() / durationSec;
            sumRps += rps;
            sumLatency += agg.getAvgLatencyMs();
            totalRequests += agg.getTotalRequests();
            sumErrors += (agg.getError5xxCount() + agg.getError4xxCount() + agg.getTimeoutCount() + agg.getConnectionFailureCount());
        }

        int count = aggregates.size();
        double meanRps = sumRps / count;
        double meanLatency = sumLatency / count;
        double meanErrorRate = totalRequests > 0 ? ((double) sumErrors / totalRequests) * 100.0 : 0.0;

        // Compute standard deviation
        double varianceRpsSum = 0.0;
        double varianceLatSum = 0.0;
        for (TelemetryAggregate agg : aggregates) {
            long durationSec = Math.max(1, Duration.between(agg.getWindowStart(), agg.getWindowEnd()).getSeconds());
            double rps = (double) agg.getTotalRequests() / durationSec;
            varianceRpsSum += Math.pow(rps - meanRps, 2);
            varianceLatSum += Math.pow(agg.getAvgLatencyMs() - meanLatency, 2);
        }

        double stdRps = Math.sqrt(varianceRpsSum / count);
        double stdLatency = Math.sqrt(varianceLatSum / count);

        return new TelemetryBaseline(meanRps, stdRps, meanLatency, stdLatency, meanErrorRate, count, true);
    }
}
