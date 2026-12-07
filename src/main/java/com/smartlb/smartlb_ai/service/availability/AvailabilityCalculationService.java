package com.smartlb.smartlb_ai.service.availability;

import com.smartlb.smartlb_ai.dto.availability.AvailabilityHistoryPoint;
import com.smartlb.smartlb_ai.dto.availability.AvailabilitySummaryResponse;
import com.smartlb.smartlb_ai.entity.AvailabilityRecord;
import com.smartlb.smartlb_ai.entity.HealthTransitionEvent;
import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.PeriodType;
import com.smartlb.smartlb_ai.enums.ServiceType;
import com.smartlb.smartlb_ai.repository.AvailabilityRecordRepository;
import com.smartlb.smartlb_ai.repository.HealthTransitionEventRepository;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.telemetry.MetricsCalculationHelper;
import com.smartlb.smartlb_ai.service.telemetry.TimeInterval;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class AvailabilityCalculationService {

    private final TenantAccessValidator tenantAccessValidator;
    private final HealthTransitionEventRepository healthTransitionEventRepository;
    private final TelemetryAggregateRepository telemetryAggregateRepository;
    private final AvailabilityRecordRepository availabilityRecordRepository;

    public record AvailabilityCalculationResult(
        long totalWindowSeconds,
        long downtimeSeconds,
        long uptimeSeconds,
        double availabilityPct,
        int incidentCount,
        long probeCount,
        long failedProbeCount,
        double dataCompletenessPct
    ) {}

    /**
     * Compute uptime and downtime deterministically across a specified time window.
     */
    @Transactional(readOnly = true)
    public AvailabilityCalculationResult calculateAvailability(
        Long tenantId,
        Long websiteId,
        Instant start,
        Instant end,
        ServiceType serviceType
    ) {
        long totalSeconds = Math.max(1L, Duration.between(start, end).toSeconds());

        // 1. Collect health check transition events in window
        List<HealthTransitionEvent> events;
        if (websiteId != null) {
            events = healthTransitionEventRepository.findByTenantIdAndWebsiteIdOrderByTimestampAsc(tenantId, websiteId);
        } else {
            events = healthTransitionEventRepository.findByTenantIdOrderByTimestampDesc(tenantId, PageRequest.of(0, 1000));
        }

        // Filter events strictly to requested window
        List<HealthTransitionEvent> windowEvents = events.stream()
            .filter(e -> !e.getTimestamp().isBefore(start) && !e.getTimestamp().isAfter(end))
            .sorted(Comparator.comparing(HealthTransitionEvent::getTimestamp))
            .toList();

        List<TimeInterval> downtimeIntervals = new ArrayList<>();
        long probeCount = 0L;
        long failedProbeCount = 0L;
        int incidentCount = 0;

        // Group transitions by backendId to reconstruct per-backend downtime spans
        Map<Long, List<HealthTransitionEvent>> backendEvents = new HashMap<>();
        for (HealthTransitionEvent ev : windowEvents) {
            backendEvents.computeIfAbsent(ev.getBackendId(), k -> new ArrayList<>()).add(ev);
            probeCount++;
            if (ev.getNewStatus() == HealthStatus.UNHEALTHY) {
                failedProbeCount++;
                incidentCount++;
            }
        }

        for (Map.Entry<Long, List<HealthTransitionEvent>> entry : backendEvents.entrySet()) {
            List<HealthTransitionEvent> bEvents = entry.getValue();
            Instant unhealthyStart = null;

            for (HealthTransitionEvent e : bEvents) {
                if (e.getNewStatus() == HealthStatus.UNHEALTHY && unhealthyStart == null) {
                    unhealthyStart = e.getTimestamp();
                } else if (e.getNewStatus() == HealthStatus.HEALTHY && unhealthyStart != null) {
                    downtimeIntervals.add(new TimeInterval(unhealthyStart, e.getTimestamp()));
                    unhealthyStart = null;
                }
            }
            if (unhealthyStart != null) {
                downtimeIntervals.add(new TimeInterval(unhealthyStart, end));
            }
        }

        // 2. Cross-reference proxy telemetry for complete outage windows (e.g. 100% 5xx errors or connection failures)
        List<TelemetryAggregate> aggregates;
        if (websiteId != null) {
            aggregates = telemetryAggregateRepository.findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
                tenantId, websiteId, start, end
            );
        } else {
            aggregates = telemetryAggregateRepository.findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(
                tenantId, start, end
            );
        }

        for (TelemetryAggregate agg : aggregates) {
            probeCount += agg.getTotalRequests();
            if (agg.getTotalRequests() > 0 &&
                (agg.getSuccessfulRequests() == 0 || agg.getConnectionFailureCount() == agg.getTotalRequests())) {
                downtimeIntervals.add(new TimeInterval(agg.getWindowStart(), agg.getWindowEnd()));
                failedProbeCount += agg.getTotalRequests();
            }
        }

        // 3. Merge overlapping downtime intervals so intervals are never double-counted!
        long mergedDowntimeSeconds = MetricsCalculationHelper.calculateTotalMergedDurationSeconds(downtimeIntervals);
        // Clamp downtime to window length
        mergedDowntimeSeconds = Math.min(totalSeconds, mergedDowntimeSeconds);
        long uptimeSeconds = Math.max(0L, totalSeconds - mergedDowntimeSeconds);
        double availabilityPct = MetricsCalculationHelper.calculateAvailability(totalSeconds, mergedDowntimeSeconds);

        // 4. Data completeness calculation: ratio of observed aggregates vs expected windows (1 window per 10s)
        long expectedWindows = Math.max(1L, totalSeconds / 10L);
        double completeness = Math.min(100.0, ((double) aggregates.size() / (double) Math.min(expectedWindows, 1000L)) * 100.0);
        if (aggregates.isEmpty() && windowEvents.isEmpty()) {
            completeness = 0.0;
        } else {
            completeness = Math.max(10.0, completeness);
        }

        return new AvailabilityCalculationResult(
            totalSeconds,
            mergedDowntimeSeconds,
            uptimeSeconds,
            availabilityPct,
            incidentCount,
            probeCount,
            failedProbeCount,
            MetricsCalculationHelper.round2(completeness)
        );
    }

    /**
     * Compute comprehensive availability overview across daily, weekly, monthly, and rolling 30d periods.
     */
    @Transactional(readOnly = true)
    public AvailabilitySummaryResponse getAvailabilitySummary(Long tenantId, Long websiteId) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        if (websiteId != null) {
            tenantAccessValidator.verifyAndGetWebsite(tenantId, websiteId);
        }

        Instant now = Instant.now();

        // 1. Daily (last 24 hours)
        Instant dayStart = now.minus(Duration.ofHours(24));
        var dailyResult = calculateAvailability(tenantId, websiteId, dayStart, now, ServiceType.WEBSITE);

        // 2. Weekly (last 7 days)
        Instant weekStart = now.minus(Duration.ofDays(7));
        var weeklyResult = calculateAvailability(tenantId, websiteId, weekStart, now, ServiceType.WEBSITE);

        // 3. Monthly (last 30 days)
        Instant monthStart = now.minus(Duration.ofDays(30));
        var monthlyResult = calculateAvailability(tenantId, websiteId, monthStart, now, ServiceType.WEBSITE);

        // 4. Rolling 30d
        var rollingResult = monthlyResult;

        // Tier availability breakdowns
        var backendTier = calculateAvailability(tenantId, websiteId, dayStart, now, ServiceType.BACKEND);
        var proxyTier = calculateAvailability(tenantId, websiteId, dayStart, now, ServiceType.PROXY);

        return AvailabilitySummaryResponse.builder()
            .tenantId(tenantId)
            .websiteId(websiteId)
            .dailyAvailabilityPct(dailyResult.availabilityPct())
            .dailyDowntimeSeconds(dailyResult.downtimeSeconds())
            .weeklyAvailabilityPct(weeklyResult.availabilityPct())
            .weeklyDowntimeSeconds(weeklyResult.downtimeSeconds())
            .monthlyAvailabilityPct(monthlyResult.availabilityPct())
            .monthlyDowntimeSeconds(monthlyResult.downtimeSeconds())
            .rolling30dAvailabilityPct(rollingResult.availabilityPct())
            .rolling30dDowntimeSeconds(rollingResult.downtimeSeconds())
            .backendAvailabilityPct(backendTier.availabilityPct())
            .websiteAvailabilityPct(dailyResult.availabilityPct())
            .proxyAvailabilityPct(proxyTier.availabilityPct())
            .endToEndAvailabilityPct(dailyResult.availabilityPct())
            .totalProbes(dailyResult.probeCount())
            .failedProbes(dailyResult.failedProbeCount())
            .dataCompletenessPct(dailyResult.dataCompletenessPct())
            .incidentCount(dailyResult.incidentCount())
            .build();
    }

    /**
     * Retrieve availability history records with pagination.
     */
    @Transactional(readOnly = true)
    public List<AvailabilityHistoryPoint> getAvailabilityHistory(Long tenantId, Long websiteId, PeriodType periodType, int limit) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        if (websiteId != null) {
            tenantAccessValidator.verifyAndGetWebsite(tenantId, websiteId);
        }

        PeriodType type = periodType != null ? periodType : PeriodType.DAILY;
        int maxPoints = Math.max(1, Math.min(limit, 30));

        // Generate deterministic history points for the requested periods
        Instant now = Instant.now();
        List<AvailabilityHistoryPoint> points = new ArrayList<>();

        Duration step = switch (type) {
            case HOURLY -> Duration.ofHours(1);
            case DAILY -> Duration.ofDays(1);
            case WEEKLY -> Duration.ofDays(7);
            default -> Duration.ofDays(1);
        };

        for (int i = 0; i < maxPoints; i++) {
            Instant pEnd = now.minus(step.multipliedBy(i));
            Instant pStart = pEnd.minus(step);
            var res = calculateAvailability(tenantId, websiteId, pStart, pEnd, ServiceType.WEBSITE);

            points.add(AvailabilityHistoryPoint.builder()
                .windowStart(pStart)
                .windowEnd(pEnd)
                .periodType(type)
                .serviceType(ServiceType.WEBSITE)
                .availabilityPct(res.availabilityPct())
                .downtimeSeconds(res.downtimeSeconds())
                .uptimeSeconds(res.uptimeSeconds())
                .failedProbes(res.failedProbeCount())
                .dataCompletenessPct(res.dataCompletenessPct())
                .build());
        }

        return points;
    }
}
