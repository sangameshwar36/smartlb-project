package com.smartlb.smartlb_ai.service.analytics;

import com.smartlb.smartlb_ai.dto.analytics.*;
import com.smartlb.smartlb_ai.dto.anomaly.RecoveryExecutionResponse;
import com.smartlb.smartlb_ai.dto.monitoring.TimeseriesDataPoint;
import com.smartlb.smartlb_ai.dto.scaling.ScalingEventResponse;
import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.AlertStatus;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.IncidentStatus;
import com.smartlb.smartlb_ai.enums.ServiceType;
import com.smartlb.smartlb_ai.repository.*;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.availability.AvailabilityCalculationService;
import com.smartlb.smartlb_ai.service.state.BackendRuntimeState;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import com.smartlb.smartlb_ai.service.telemetry.MetricsCalculationHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.RuntimeMXBean;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PerformanceAnalyticsService {

    private final TenantAccessValidator tenantAccessValidator;
    private final TelemetryAggregateRepository telemetryAggregateRepository;
    private final WebsiteRepository websiteRepository;
    private final BackendServerRepository backendServerRepository;
    private final BackendStateTracker backendStateTracker;
    private final IncidentRepository incidentRepository;
    private final AlertRecordRepository alertRecordRepository;
    private final ScalingPolicyRepository scalingPolicyRepository;
    private final ScalingEventRepository scalingEventRepository;
    private final RecoveryExecutionRepository recoveryExecutionRepository;
    private final AvailabilityCalculationService availabilityCalculationService;

    public record TimeRange(Instant start, Instant end, long durationSeconds) {}

    public TimeRange resolveTimeRange(Integer minutesBack, Instant customStart, Instant customEnd) {
        Instant end = customEnd != null ? customEnd : Instant.now();
        Instant start;
        if (customStart != null) {
            start = customStart;
        } else {
            int minutes = (minutesBack != null && minutesBack > 0) ? minutesBack : 60;
            // Cap to 30 days (43200 minutes)
            minutes = Math.min(minutes, 43200);
            start = end.minus(Duration.ofMinutes(minutes));
        }
        if (start.isAfter(end)) {
            Instant tmp = start;
            start = end;
            end = tmp;
        }
        long durationSec = Math.max(1L, Duration.between(start, end).toSeconds());
        return new TimeRange(start, end, durationSec);
    }

    /**
     * Comprehensive real-time and historical analytics overview.
     */
    @Transactional(readOnly = true)
    public AnalyticsOverviewResponse getOverview(Long tenantId, Long websiteId, Integer minutesBack, Instant start, Instant end) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        if (websiteId != null) {
            tenantAccessValidator.verifyAndGetWebsite(tenantId, websiteId);
        }

        TimeRange tr = resolveTimeRange(minutesBack, start, end);
        List<TelemetryAggregate> aggregates = queryAggregates(tenantId, websiteId, tr.start(), tr.end());

        long totalRequests = 0L;
        long successfulRequests = 0L;
        long error4xx = 0L;
        long error5xx = 0L;
        long timeouts = 0L;
        long connFailures = 0L;
        double weightedLatencySum = 0.0;
        double peakRps = 0.0;
        Instant peakRpsTimestamp = null;

        for (TelemetryAggregate agg : aggregates) {
            totalRequests += agg.getTotalRequests();
            successfulRequests += agg.getSuccessfulRequests();
            error4xx += agg.getError4xxCount();
            error5xx += agg.getError5xxCount();
            timeouts += agg.getTimeoutCount();
            connFailures += agg.getConnectionFailureCount();
            weightedLatencySum += (agg.getAvgLatencyMs() * agg.getTotalRequests());

            if (agg.getRequestsPerSec() > peakRps) {
                peakRps = agg.getRequestsPerSec();
                peakRpsTimestamp = agg.getWindowStart();
            }
        }

        double successPct = totalRequests > 0 ? ((double) successfulRequests / (double) totalRequests) * 100.0 : 100.0;
        double errorPct = totalRequests > 0 ? ((double) (error4xx + error5xx) / (double) totalRequests) * 100.0 : 0.0;
        double avgLatency = totalRequests > 0 ? (weightedLatencySum / (double) totalRequests) : 0.0;
        double rps = (double) totalRequests / (double) tr.durationSeconds();

        // Exact percentiles from aggregates
        var percentiles = MetricsCalculationHelper.calculatePercentilesFromAggregates(aggregates);

        // Availability calculation
        var avail = availabilityCalculationService.calculateAvailability(
            tenantId, websiteId, tr.start(), tr.end(), ServiceType.WEBSITE
        );

        // Backend health status counts
        var backendStats = countBackendHealth(tenantId, websiteId);

        // Incidents and Alerts
        long activeIncidents = websiteId != null
            ? incidentRepository.countByWebsiteIdAndStatus(websiteId, IncidentStatus.OPEN)
            : incidentRepository.countByTenantIdAndStatus(tenantId, IncidentStatus.OPEN);

        long openAlerts = alertRecordRepository.countByTenantIdAndStatus(tenantId, AlertStatus.OPEN);

        // Active replicas
        int activeReplicas = backendStats.total();

        return AnalyticsOverviewResponse.builder()
            .tenantId(tenantId)
            .totalRequests(totalRequests)
            .requestsPerSec(MetricsCalculationHelper.round2(rps))
            .peakRps(MetricsCalculationHelper.round2(peakRps))
            .peakRpsTimestamp(peakRpsTimestamp)
            .successfulRequests(successfulRequests)
            .failedRequests(error4xx + error5xx + timeouts + connFailures)
            .successPercentage(MetricsCalculationHelper.round2(successPct))
            .errorRatePercentage(MetricsCalculationHelper.round2(errorPct))
            .avgLatencyMs(MetricsCalculationHelper.round2(avgLatency))
            .p50LatencyMs(percentiles.p50())
            .p90LatencyMs(percentiles.p90())
            .p95LatencyMs(percentiles.p95())
            .p99LatencyMs(percentiles.p99())
            .maxLatencyMs(percentiles.max())
            .availabilityPercentage(avail.availabilityPct())
            .totalDowntimeSeconds(avail.downtimeSeconds())
            .healthyBackends(backendStats.healthy())
            .unhealthyBackends(backendStats.unhealthy())
            .totalBackends(backendStats.total())
            .activeIncidents(activeIncidents)
            .openAlerts(openAlerts)
            .activeReplicas(activeReplicas)
            .windowStart(tr.start())
            .windowEnd(tr.end())
            .build();
    }

    /**
     * Traffic metrics, HTTP status distribution, and timeseries trend.
     */
    @Transactional(readOnly = true)
    public TrafficAnalyticsResponse getTraffic(Long tenantId, Long websiteId, Integer minutesBack, Instant start, Instant end) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        if (websiteId != null) {
            tenantAccessValidator.verifyAndGetWebsite(tenantId, websiteId);
        }

        TimeRange tr = resolveTimeRange(minutesBack, start, end);
        List<TelemetryAggregate> aggregates = queryAggregates(tenantId, websiteId, tr.start(), tr.end());

        long totalRequests = 0L;
        long successful2xx = 0L;
        long error4xx = 0L;
        long error5xx = 0L;
        double peakRps = 0.0;
        Instant peakRpsTimestamp = null;

        Map<String, Long> requestsByWebsite = new HashMap<>();
        Map<String, Long> requestsByBackend = new HashMap<>();

        // Cache website & backend names
        Map<Long, String> websiteNames = websiteRepository.findByTenant(tenantAccessValidator.verifyAndGetTenant(tenantId)).stream()
            .collect(Collectors.toMap(Website::getId, Website::getDomain));

        for (TelemetryAggregate agg : aggregates) {
            totalRequests += agg.getTotalRequests();
            successful2xx += agg.getSuccessfulRequests();
            error4xx += agg.getError4xxCount();
            error5xx += agg.getError5xxCount();

            if (agg.getRequestsPerSec() > peakRps) {
                peakRps = agg.getRequestsPerSec();
                peakRpsTimestamp = agg.getWindowStart();
            }

            String siteName = websiteNames.getOrDefault(agg.getWebsiteId(), "site-" + agg.getWebsiteId());
            requestsByWebsite.put(siteName, requestsByWebsite.getOrDefault(siteName, 0L) + agg.getTotalRequests());

            String backendName = "backend-" + agg.getBackendId();
            requestsByBackend.put(backendName, requestsByBackend.getOrDefault(backendName, 0L) + agg.getTotalRequests());
        }

        double rps = (double) totalRequests / (double) tr.durationSeconds();

        Map<String, Long> statusCodes = new LinkedHashMap<>();
        statusCodes.put("2xx/3xx", successful2xx);
        statusCodes.put("4xx", error4xx);
        statusCodes.put("5xx", error5xx);

        // Group into TimeseriesDataPoints by window start
        Map<Instant, List<TelemetryAggregate>> grouped = aggregates.stream()
            .collect(Collectors.groupingBy(TelemetryAggregate::getWindowStart, TreeMap::new, Collectors.toList()));

        List<TimeseriesDataPoint> points = new ArrayList<>();
        for (Map.Entry<Instant, List<TelemetryAggregate>> entry : grouped.entrySet()) {
            Instant ts = entry.getKey();
            List<TelemetryAggregate> aggs = entry.getValue();

            long total = aggs.stream().mapToLong(TelemetryAggregate::getTotalRequests).sum();
            long success = aggs.stream().mapToLong(TelemetryAggregate::getSuccessfulRequests).sum();
            long e4xx = aggs.stream().mapToLong(TelemetryAggregate::getError4xxCount).sum();
            long e5xx = aggs.stream().mapToLong(TelemetryAggregate::getError5xxCount).sum();
            long timeout = aggs.stream().mapToLong(TelemetryAggregate::getTimeoutCount).sum();
            long connFail = aggs.stream().mapToLong(TelemetryAggregate::getConnectionFailureCount).sum();
            double pRps = aggs.stream().mapToDouble(TelemetryAggregate::getRequestsPerSec).sum();
            double avgLat = aggs.stream().mapToDouble(a -> a.getAvgLatencyMs() * a.getTotalRequests()).sum() / Math.max(1, total);
            double p95 = aggs.stream().mapToDouble(TelemetryAggregate::getP95LatencyMs).max().orElse(0.0);

            points.add(TimeseriesDataPoint.builder()
                .timestamp(ts)
                .totalRequests(total)
                .successfulRequests(success)
                .error4xxCount(e4xx)
                .error5xxCount(e5xx)
                .timeoutCount(timeout)
                .connectionFailureCount(connFail)
                .requestsPerSec(MetricsCalculationHelper.round2(pRps))
                .avgLatencyMs(MetricsCalculationHelper.round2(avgLat))
                .p95LatencyMs(MetricsCalculationHelper.round2(p95))
                .build());
        }

        return TrafficAnalyticsResponse.builder()
            .tenantId(tenantId)
            .totalRequests(totalRequests)
            .requestsPerSec(MetricsCalculationHelper.round2(rps))
            .peakRps(MetricsCalculationHelper.round2(peakRps))
            .peakRpsTimestamp(peakRpsTimestamp)
            .statusCodeDistribution(statusCodes)
            .requestsByWebsite(requestsByWebsite)
            .requestsByBackend(requestsByBackend)
            .timeseries(points)
            .windowStart(tr.start())
            .windowEnd(tr.end())
            .build();
    }

    /**
     * Latency percentiles, slow backend identification, and comparative period analytics.
     */
    @Transactional(readOnly = true)
    public PerformanceAnalyticsResponse getPerformance(Long tenantId, Long websiteId, Integer minutesBack, Instant start, Instant end) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        if (websiteId != null) {
            tenantAccessValidator.verifyAndGetWebsite(tenantId, websiteId);
        }

        TimeRange tr = resolveTimeRange(minutesBack, start, end);
        List<TelemetryAggregate> currentAggs = queryAggregates(tenantId, websiteId, tr.start(), tr.end());

        long totalRequests = 0L;
        long errorCount = 0L;
        double weightedLatencySum = 0.0;

        for (TelemetryAggregate agg : currentAggs) {
            totalRequests += agg.getTotalRequests();
            errorCount += (agg.getError4xxCount() + agg.getError5xxCount());
            weightedLatencySum += (agg.getAvgLatencyMs() * agg.getTotalRequests());
        }

        double avgLatency = totalRequests > 0 ? (weightedLatencySum / (double) totalRequests) : 0.0;
        double errorRatePct = totalRequests > 0 ? ((double) errorCount / (double) totalRequests) * 100.0 : 0.0;

        var percentiles = MetricsCalculationHelper.calculatePercentilesFromAggregates(currentAggs);

        // Latency timeseries
        Map<Instant, List<TelemetryAggregate>> grouped = currentAggs.stream()
            .collect(Collectors.groupingBy(TelemetryAggregate::getWindowStart, TreeMap::new, Collectors.toList()));

        List<PerformanceAnalyticsResponse.LatencyDataPoint> latencyPoints = new ArrayList<>();
        for (Map.Entry<Instant, List<TelemetryAggregate>> entry : grouped.entrySet()) {
            Instant ts = entry.getKey();
            List<TelemetryAggregate> aggs = entry.getValue();
            var windowP = MetricsCalculationHelper.calculatePercentilesFromAggregates(aggs);
            long winTotal = aggs.stream().mapToLong(TelemetryAggregate::getTotalRequests).sum();
            double winAvg = aggs.stream().mapToDouble(a -> a.getAvgLatencyMs() * a.getTotalRequests()).sum() / Math.max(1, winTotal);

            latencyPoints.add(PerformanceAnalyticsResponse.LatencyDataPoint.builder()
                .timestamp(ts)
                .avgLatencyMs(MetricsCalculationHelper.round2(winAvg))
                .p50LatencyMs(windowP.p50())
                .p90LatencyMs(windowP.p90())
                .p95LatencyMs(windowP.p95())
                .p99LatencyMs(windowP.p99())
                .totalRequests(winTotal)
                .build());
        }

        // Identify Slow Backends:
        // A backend is marked slow if its average latency is >= 1.25x the platform average and handled >= 5 requests
        List<PerformanceAnalyticsResponse.SlowBackendInfo> slowBackends = new ArrayList<>();
        Map<Long, List<TelemetryAggregate>> byBackend = currentAggs.stream()
            .collect(Collectors.groupingBy(TelemetryAggregate::getBackendId));

        for (Map.Entry<Long, List<TelemetryAggregate>> entry : byBackend.entrySet()) {
            Long bId = entry.getKey();
            List<TelemetryAggregate> bAggs = entry.getValue();
            long bTotal = bAggs.stream().mapToLong(TelemetryAggregate::getTotalRequests).sum();
            if (bTotal == 0) continue;

            double bAvg = bAggs.stream().mapToDouble(a -> a.getAvgLatencyMs() * a.getTotalRequests()).sum() / (double) bTotal;
            var bP = MetricsCalculationHelper.calculatePercentilesFromAggregates(bAggs);
            long bErrors = bAggs.stream().mapToLong(a -> a.getError4xxCount() + a.getError5xxCount()).sum();
            double bErrPct = ((double) bErrors / (double) bTotal) * 100.0;

            if (bAvg > Math.max(200.0, avgLatency * 1.25) || bErrPct > 5.0) {
                var serverOpt = backendServerRepository.findById(bId);
                String name = serverOpt.map(BackendServer::getName).orElse("Backend-" + bId);
                String host = serverOpt.map(BackendServer::getHost).orElse("unknown");
                int port = serverOpt.map(BackendServer::getPort).orElse(0);

                slowBackends.add(PerformanceAnalyticsResponse.SlowBackendInfo.builder()
                    .backendId(bId)
                    .backendName(name)
                    .host(host)
                    .port(port)
                    .avgLatencyMs(MetricsCalculationHelper.round2(bAvg))
                    .p95LatencyMs(bP.p95())
                    .errorRatePct(MetricsCalculationHelper.round2(bErrPct))
                    .totalRequests(bTotal)
                    .build());
            }
        }

        // Previous period comparison (same duration immediately preceding window start)
        Instant prevStart = tr.start().minus(Duration.ofSeconds(tr.durationSeconds()));
        Instant prevEnd = tr.start();
        List<TelemetryAggregate> prevAggs = queryAggregates(tenantId, websiteId, prevStart, prevEnd);

        long prevRequests = 0L;
        long prevErrors = 0L;
        double prevWeightedLat = 0.0;

        for (TelemetryAggregate agg : prevAggs) {
            prevRequests += agg.getTotalRequests();
            prevErrors += (agg.getError4xxCount() + agg.getError5xxCount());
            prevWeightedLat += (agg.getAvgLatencyMs() * agg.getTotalRequests());
        }

        double prevAvgLat = prevRequests > 0 ? (prevWeightedLat / (double) prevRequests) : 0.0;
        double prevErrPct = prevRequests > 0 ? ((double) prevErrors / (double) prevRequests) * 100.0 : 0.0;

        Double reqChangePct = prevRequests > 0 ? ((double) (totalRequests - prevRequests) / (double) prevRequests) * 100.0 : null;
        Double latChangePct = prevAvgLat > 0 ? ((avgLatency - prevAvgLat) / prevAvgLat) * 100.0 : null;
        Double errChangePct = prevErrPct > 0 ? ((errorRatePct - prevErrPct) / prevErrPct) * 100.0 : null;

        var comparison = PerformanceAnalyticsResponse.PeriodComparison.builder()
            .currentRequests(totalRequests)
            .previousRequests(prevRequests)
            .requestChangePct(reqChangePct != null ? MetricsCalculationHelper.round2(reqChangePct) : null)
            .currentAvgLatencyMs(MetricsCalculationHelper.round2(avgLatency))
            .previousAvgLatencyMs(MetricsCalculationHelper.round2(prevAvgLat))
            .latencyChangePct(latChangePct != null ? MetricsCalculationHelper.round2(latChangePct) : null)
            .currentErrorRatePct(MetricsCalculationHelper.round2(errorRatePct))
            .previousErrorRatePct(MetricsCalculationHelper.round2(prevErrPct))
            .errorRateChangePct(errChangePct != null ? MetricsCalculationHelper.round2(errChangePct) : null)
            .build();

        return PerformanceAnalyticsResponse.builder()
            .tenantId(tenantId)
            .avgLatencyMs(MetricsCalculationHelper.round2(avgLatency))
            .p50LatencyMs(percentiles.p50())
            .p90LatencyMs(percentiles.p90())
            .p95LatencyMs(percentiles.p95())
            .p99LatencyMs(percentiles.p99())
            .maxLatencyMs(percentiles.max())
            .latencyTimeseries(latencyPoints)
            .slowBackends(slowBackends)
            .comparison(comparison)
            .windowStart(tr.start())
            .windowEnd(tr.end())
            .build();
    }

    /**
     * Per-backend granular performance analytics and traffic distribution.
     */
    @Transactional(readOnly = true)
    public List<BackendAnalyticsResponse> getBackends(Long tenantId, Long websiteId, Integer minutesBack, Instant start, Instant end) {
        Tenant tenant = tenantAccessValidator.verifyAndGetTenant(tenantId);
        List<Website> websites;
        if (websiteId != null) {
            websites = List.of(tenantAccessValidator.verifyAndGetWebsite(tenantId, websiteId));
        } else {
            websites = websiteRepository.findByTenant(tenant);
        }

        TimeRange tr = resolveTimeRange(minutesBack, start, end);
        List<TelemetryAggregate> allAggs = queryAggregates(tenantId, websiteId, tr.start(), tr.end());
        long grandTotalRequests = allAggs.stream().mapToLong(TelemetryAggregate::getTotalRequests).sum();

        List<BackendAnalyticsResponse> results = new ArrayList<>();

        for (Website site : websites) {
            List<BackendServer> servers = backendServerRepository.findByWebsite(site);
            for (BackendServer server : servers) {
                List<TelemetryAggregate> bAggs = allAggs.stream()
                    .filter(a -> a.getBackendId().equals(server.getId()))
                    .toList();

                long total = bAggs.stream().mapToLong(TelemetryAggregate::getTotalRequests).sum();
                long e4xx = bAggs.stream().mapToLong(TelemetryAggregate::getError4xxCount).sum();
                long e5xx = bAggs.stream().mapToLong(TelemetryAggregate::getError5xxCount).sum();
                long errors = e4xx + e5xx;

                double share = grandTotalRequests > 0 ? ((double) total / (double) grandTotalRequests) * 100.0 : 0.0;
                double avgLat = total > 0 ? (bAggs.stream().mapToDouble(a -> a.getAvgLatencyMs() * a.getTotalRequests()).sum() / (double) total) : 0.0;
                var bPercentiles = MetricsCalculationHelper.calculatePercentilesFromAggregates(bAggs);
                double errPct = total > 0 ? ((double) errors / (double) total) * 100.0 : 0.0;

                int active = backendStateTracker.getActiveRequests(server.getId());
                HealthStatus health = backendStateTracker.getRuntimeHealth(server);
                BackendRuntimeState state = backendStateTracker.getOrCreate(server);

                // Backend availability
                double bAvailability = total > 0 ? Math.max(0.0, 100.0 - errPct) : (health == HealthStatus.HEALTHY ? 100.0 : 0.0);

                results.add(BackendAnalyticsResponse.builder()
                    .backendId(server.getId())
                    .name(server.getName())
                    .host(server.getHost())
                    .port(server.getPort())
                    .websiteId(site.getId())
                    .websiteDomain(site.getDomain())
                    .weight(server.getWeight())
                    .enabled(server.isEnabled())
                    .healthStatus(health)
                    .circuitBreakerState(state.getCircuitBreakerState())
                    .activeRequests(active)
                    .totalRequests(total)
                    .requestSharePct(MetricsCalculationHelper.round2(share))
                    .avgLatencyMs(MetricsCalculationHelper.round2(avgLat))
                    .p95LatencyMs(bPercentiles.p95())
                    .errorRequests(errors)
                    .errorRatePct(MetricsCalculationHelper.round2(errPct))
                    .availabilityPct(MetricsCalculationHelper.round2(bAvailability))
                    .healthCheckFailures((long) state.getConsecutiveFailures().get())
                    .build());
            }
        }

        return results;
    }

    /**
     * Infrastructure metrics, replica counts, scaling operations, and scaling impact.
     */
    @Transactional(readOnly = true)
    public InfrastructureAnalyticsResponse getInfrastructure(Long tenantId, Long websiteId) {
        Tenant tenant = tenantAccessValidator.verifyAndGetTenant(tenantId);
        List<Website> websites;
        if (websiteId != null) {
            websites = List.of(tenantAccessValidator.verifyAndGetWebsite(tenantId, websiteId));
        } else {
            websites = websiteRepository.findByTenant(tenant);
        }

        // JVM Telemetry
        MemoryMXBean memBean = ManagementFactory.getMemoryMXBean();
        long heapUsed = memBean.getHeapMemoryUsage().getUsed();
        long heapMax = memBean.getHeapMemoryUsage().getMax();
        long nonHeapUsed = memBean.getNonHeapMemoryUsage().getUsed();

        RuntimeMXBean runtimeBean = ManagementFactory.getRuntimeMXBean();
        long uptimeSec = runtimeBean.getUptime() / 1000L;
        int processors = Runtime.getRuntime().availableProcessors();

        OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
        double cpuLoad = osBean.getSystemLoadAverage();

        // Replica counts & scaling policies
        int currentReplicas = 0;
        int minReplicas = 0;
        int maxReplicas = 0;

        for (Website w : websites) {
            currentReplicas += backendServerRepository.countByWebsiteAndEnabledTrue(w);
            var policyOpt = scalingPolicyRepository.findByWebsite(w);
            if (policyOpt.isPresent()) {
                minReplicas += policyOpt.get().getMinReplicas();
                maxReplicas += policyOpt.get().getMaxReplicas();
            } else {
                minReplicas += 1;
                maxReplicas += 5;
            }
        }

        // Recent Scaling Events
        List<ScalingEvent> scalingEvents = websiteId != null
            ? scalingEventRepository.findByWebsiteIdOrderByCreatedAtDesc(websiteId, PageRequest.of(0, 10)).getContent()
            : scalingEventRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, PageRequest.of(0, 10)).getContent();

        long successfulScales = scalingEvents.stream()
            .filter(e -> e.getStatus() == com.smartlb.smartlb_ai.enums.ScalingOperationStatus.SUCCEEDED)
            .count();
        double scaleSuccessRate = scalingEvents.isEmpty() ? 100.0 : ((double) successfulScales / (double) scalingEvents.size()) * 100.0;

        List<ScalingEventResponse> scalingDtos = scalingEvents.stream().map(ScalingEventResponse::fromEntity).toList();

        // Recent Self-Healing Recovery Executions
        List<RecoveryExecution> recoveries = websiteId != null
            ? recoveryExecutionRepository.findByWebsiteIdOrderByStartedAtDesc(websiteId, PageRequest.of(0, 10)).getContent()
            : recoveryExecutionRepository.findByTenantIdOrderByStartedAtDesc(tenantId, PageRequest.of(0, 10)).getContent();

        List<RecoveryExecutionResponse> recoveryDtos = recoveries.stream().map(RecoveryExecutionResponse::fromEntity).toList();

        // Before vs After Scaling Performance Impact
        InfrastructureAnalyticsResponse.ScalingImpact impact = computeScalingImpact(scalingEvents, tenantId, websiteId);

        return InfrastructureAnalyticsResponse.builder()
            .tenantId(tenantId)
            .jvmHeapUsedBytes(heapUsed)
            .jvmHeapMaxBytes(heapMax)
            .jvmNonHeapUsedBytes(nonHeapUsed)
            .jvmUptimeSeconds(uptimeSec)
            .availableProcessors(processors)
            .systemCpuLoadPct(Math.max(0.0, MetricsCalculationHelper.round2(cpuLoad * 10.0)))
            .currentReplicas(currentReplicas)
            .minReplicas(minReplicas)
            .maxReplicas(maxReplicas)
            .scalingSuccessRatePct(MetricsCalculationHelper.round2(scaleSuccessRate))
            .recentScalingEvents(scalingDtos)
            .recentRecoveryActions(recoveryDtos)
            .scalingImpact(impact)
            .build();
    }

    private InfrastructureAnalyticsResponse.ScalingImpact computeScalingImpact(
        List<ScalingEvent> events, Long tenantId, Long websiteId
    ) {
        Optional<ScalingEvent> lastCompleted = events.stream()
            .filter(e -> e.getStatus() == com.smartlb.smartlb_ai.enums.ScalingOperationStatus.SUCCEEDED && e.getCompletedAt() != null)
            .findFirst();

        if (lastCompleted.isEmpty()) {
            return InfrastructureAnalyticsResponse.ScalingImpact.builder()
                .preScalingAvgLatencyMs(0.0)
                .postScalingAvgLatencyMs(0.0)
                .preScalingErrorRatePct(0.0)
                .postScalingErrorRatePct(0.0)
                .preScalingRps(0.0)
                .postScalingRps(0.0)
                .build();
        }

        Instant scaleTime = lastCompleted.get().getCompletedAt();
        Instant preStart = scaleTime.minus(Duration.ofMinutes(15));
        Instant postEnd = scaleTime.plus(Duration.ofMinutes(15));

        List<TelemetryAggregate> preAggs = queryAggregates(tenantId, websiteId, preStart, scaleTime);
        List<TelemetryAggregate> postAggs = queryAggregates(tenantId, websiteId, scaleTime, postEnd);

        long preReq = preAggs.stream().mapToLong(TelemetryAggregate::getTotalRequests).sum();
        long postReq = postAggs.stream().mapToLong(TelemetryAggregate::getTotalRequests).sum();

        double preLat = preReq > 0 ? (preAggs.stream().mapToDouble(a -> a.getAvgLatencyMs() * a.getTotalRequests()).sum() / (double) preReq) : 0.0;
        double postLat = postReq > 0 ? (postAggs.stream().mapToDouble(a -> a.getAvgLatencyMs() * a.getTotalRequests()).sum() / (double) postReq) : 0.0;

        long preErr = preAggs.stream().mapToLong(a -> a.getError4xxCount() + a.getError5xxCount()).sum();
        long postErr = postAggs.stream().mapToLong(a -> a.getError4xxCount() + a.getError5xxCount()).sum();

        double preErrPct = preReq > 0 ? ((double) preErr / (double) preReq) * 100.0 : 0.0;
        double postErrPct = postReq > 0 ? ((double) postErr / (double) postReq) * 100.0 : 0.0;

        double preRps = (double) preReq / 900.0;
        double postRps = (double) postReq / 900.0;

        return InfrastructureAnalyticsResponse.ScalingImpact.builder()
            .preScalingAvgLatencyMs(MetricsCalculationHelper.round2(preLat))
            .postScalingAvgLatencyMs(MetricsCalculationHelper.round2(postLat))
            .preScalingErrorRatePct(MetricsCalculationHelper.round2(preErrPct))
            .postScalingErrorRatePct(MetricsCalculationHelper.round2(postErrPct))
            .preScalingRps(MetricsCalculationHelper.round2(preRps))
            .postScalingRps(MetricsCalculationHelper.round2(postRps))
            .build();
    }

    private List<TelemetryAggregate> queryAggregates(Long tenantId, Long websiteId, Instant start, Instant end) {
        if (websiteId != null) {
            return telemetryAggregateRepository.findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
                tenantId, websiteId, start, end
            );
        } else {
            return telemetryAggregateRepository.findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(
                tenantId, start, end
            );
        }
    }

    private record BackendHealthSummary(int healthy, int unhealthy, int total) {}

    private BackendHealthSummary countBackendHealth(Long tenantId, Long websiteId) {
        Tenant tenant = tenantAccessValidator.verifyAndGetTenant(tenantId);
        List<Website> websites = websiteId != null
            ? List.of(tenantAccessValidator.verifyAndGetWebsite(tenantId, websiteId))
            : websiteRepository.findByTenant(tenant);

        int total = 0;
        int healthy = 0;
        int unhealthy = 0;

        for (Website w : websites) {
            List<BackendServer> servers = backendServerRepository.findByWebsite(w);
            total += servers.size();
            for (BackendServer s : servers) {
                HealthStatus h = backendStateTracker.getRuntimeHealth(s);
                if (h == HealthStatus.HEALTHY) {
                    healthy++;
                } else if (h == HealthStatus.UNHEALTHY) {
                    unhealthy++;
                }
            }
        }
        return new BackendHealthSummary(healthy, unhealthy, total);
    }
}
