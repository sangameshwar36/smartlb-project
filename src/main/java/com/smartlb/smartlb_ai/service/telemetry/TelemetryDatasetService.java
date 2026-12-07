package com.smartlb.smartlb_ai.service.telemetry;

import com.smartlb.smartlb_ai.dto.telemetry.TelemetryDatasetPoint;
import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Service providing chronological, tenant-isolated dataset extraction from historical telemetry.
 */
@Service
@Slf4j
public class TelemetryDatasetService {

    private final TenantAccessValidator tenantAccessValidator;
    private final TelemetryAggregateRepository telemetryAggregateRepository;

    public TelemetryDatasetService(
        TenantAccessValidator tenantAccessValidator,
        TelemetryAggregateRepository telemetryAggregateRepository
    ) {
        this.tenantAccessValidator = tenantAccessValidator;
        this.telemetryAggregateRepository = telemetryAggregateRepository;
    }

    /**
     * Extract chronological historical observation dataset for a website under a tenant.
     * Enforces strict tenant isolation.
     */
    @Transactional(readOnly = true)
    public List<TelemetryDatasetPoint> getWebsiteDataset(
        Long tenantId,
        Long websiteId,
        Integer minutesBack
    ) {
        tenantAccessValidator.verifyAndGetWebsite(tenantId, websiteId);

        int minutes = (minutesBack != null && minutesBack > 0) ? minutesBack : 60;
        Instant end = Instant.now();
        Instant start = end.minus(Duration.ofMinutes(minutes));

        List<TelemetryAggregate> aggregates = telemetryAggregateRepository
            .findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
                tenantId, websiteId, start, end
            );

        if (aggregates.isEmpty()) {
            return List.of();
        }

        // Group by windowStart to sum website-level load
        Map<Instant, List<TelemetryAggregate>> grouped = new TreeMap<>();
        for (TelemetryAggregate agg : aggregates) {
            grouped.computeIfAbsent(agg.getWindowStart(), k -> new ArrayList<>()).add(agg);
        }

        List<TelemetryDatasetPoint> points = new ArrayList<>();
        for (Map.Entry<Instant, List<TelemetryAggregate>> entry : grouped.entrySet()) {
            Instant ts = entry.getKey();
            List<TelemetryAggregate> aggs = entry.getValue();

            long total = aggs.stream().mapToLong(TelemetryAggregate::getTotalRequests).sum();
            double rps = aggs.stream().mapToDouble(TelemetryAggregate::getRequestsPerSec).sum();
            long error4xx = aggs.stream().mapToLong(TelemetryAggregate::getError4xxCount).sum();
            long error5xx = aggs.stream().mapToLong(TelemetryAggregate::getError5xxCount).sum();
            long connFail = aggs.stream().mapToLong(TelemetryAggregate::getConnectionFailureCount).sum();
            long timeouts = aggs.stream().mapToLong(TelemetryAggregate::getTimeoutCount).sum();
            long totalErrors = error4xx + error5xx + connFail + timeouts;

            double errorRate = total > 0 ? ((double) totalErrors / total) * 100.0 : 0.0;
            double avgLatency = total > 0
                ? aggs.stream().mapToDouble(a -> a.getAvgLatencyMs() * a.getTotalRequests()).sum() / total
                : 0.0;

            points.add(TelemetryDatasetPoint.builder()
                .timestamp(ts)
                .tenantId(tenantId)
                .websiteId(websiteId)
                .totalRequests(total)
                .requestsPerSec(Math.round(rps * 100.0) / 100.0)
                .avgLatencyMs(Math.round(avgLatency * 100.0) / 100.0)
                .errorRatePercent(Math.round(errorRate * 100.0) / 100.0)
                .isSynthetic(false)
                .build());
        }

        return points;
    }
}
