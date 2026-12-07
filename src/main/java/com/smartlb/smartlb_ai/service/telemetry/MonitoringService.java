package com.smartlb.smartlb_ai.service.telemetry;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.monitoring.*;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.HealthTransitionEvent;
import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.HealthTransitionEventRepository;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.state.BackendRuntimeState;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.RuntimeMXBean;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Service providing tenant-isolated monitoring and observability metrics.
 */
@Service
@Slf4j
public class MonitoringService {

    private final SmartLbProperties properties;
    private final TenantAccessValidator tenantAccessValidator;
    private final TelemetryAggregateRepository telemetryAggregateRepository;
    private final HealthTransitionEventRepository healthTransitionEventRepository;
    private final WebsiteRepository websiteRepository;
    private final BackendServerRepository backendServerRepository;
    private final BackendStateTracker backendStateTracker;

    public MonitoringService(
        SmartLbProperties properties,
        TenantAccessValidator tenantAccessValidator,
        TelemetryAggregateRepository telemetryAggregateRepository,
        HealthTransitionEventRepository healthTransitionEventRepository,
        WebsiteRepository websiteRepository,
        BackendServerRepository backendServerRepository,
        BackendStateTracker backendStateTracker
    ) {
        this.properties = properties;
        this.tenantAccessValidator = tenantAccessValidator;
        this.telemetryAggregateRepository = telemetryAggregateRepository;
        this.healthTransitionEventRepository = healthTransitionEventRepository;
        this.websiteRepository = websiteRepository;
        this.backendServerRepository = backendServerRepository;
        this.backendStateTracker = backendStateTracker;
    }

    /**
     * Compute overview telemetry metrics for a tenant within a validated time range.
     */
    @Transactional(readOnly = true)
    public MonitoringOverviewResponse getTenantOverview(Long tenantId, Integer minutesBack) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);

        int minutes = (minutesBack != null && minutesBack > 0) ? minutesBack : 60;
        int maxMinutes = properties.getTelemetry().getMaxQueryWindowMinutes();
        if (minutes > maxMinutes) {
            minutes = maxMinutes;
        }

        Instant end = Instant.now();
        Instant start = end.minus(Duration.ofMinutes(minutes));

        List<TelemetryAggregate> aggregates =
            telemetryAggregateRepository.findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(tenantId, start, end);

        long totalRequests = 0;
        long successfulRequests = 0;
        long error4xx = 0;
        long error5xx = 0;
        long timeouts = 0;
        long connFailures = 0;
        double weightedLatencySum = 0;

        for (TelemetryAggregate agg : aggregates) {
            totalRequests += agg.getTotalRequests();
            successfulRequests += agg.getSuccessfulRequests();
            error4xx += agg.getError4xxCount();
            error5xx += agg.getError5xxCount();
            timeouts += agg.getTimeoutCount();
            connFailures += agg.getConnectionFailureCount();
            weightedLatencySum += (agg.getAvgLatencyMs() * agg.getTotalRequests());
        }

        double successPct = totalRequests > 0 ? ((double) successfulRequests / totalRequests) * 100.0 : 100.0;
        double errorPct = totalRequests > 0 ? ((double) (error4xx + error5xx) / totalRequests) * 100.0 : 0.0;
        double avgLatency = totalRequests > 0 ? (weightedLatencySum / totalRequests) : 0.0;
        double durationSec = Math.max(1, Duration.between(start, end).toSeconds());
        double rps = (double) totalRequests / durationSec;

        // Approximate percentiles from window aggregates if present
        double p50 = aggregates.isEmpty() ? 0.0 : aggregates.stream().mapToDouble(TelemetryAggregate::getP50LatencyMs).average().orElse(0.0);
        double p95 = aggregates.isEmpty() ? 0.0 : aggregates.stream().mapToDouble(TelemetryAggregate::getP95LatencyMs).max().orElse(0.0);
        double p99 = aggregates.isEmpty() ? 0.0 : aggregates.stream().mapToDouble(TelemetryAggregate::getP99LatencyMs).max().orElse(0.0);

        // Backend health server counts
        var tenantEntity = tenantAccessValidator.verifyAndGetTenant(tenantId);
        List<Website> websites = websiteRepository.findByTenant(tenantEntity);
        int totalWebsites = websites.size();

        int totalServers = 0;
        int healthy = 0;
        int unhealthy = 0;
        int unknown = 0;

        for (Website w : websites) {
            List<BackendServer> servers = backendServerRepository.findByWebsite(w);
            totalServers += servers.size();
            for (BackendServer s : servers) {
                HealthStatus status = backendStateTracker.getRuntimeHealth(s);
                if (status == HealthStatus.HEALTHY) {
                    healthy++;
                } else if (status == HealthStatus.UNHEALTHY) {
                    unhealthy++;
                } else {
                    unknown++;
                }
            }
        }

        // JVM telemetry
        MemoryMXBean memBean = ManagementFactory.getMemoryMXBean();
        long heapUsed = memBean.getHeapMemoryUsage().getUsed();
        long heapMax = memBean.getHeapMemoryUsage().getMax();
        RuntimeMXBean runtimeBean = ManagementFactory.getRuntimeMXBean();
        long uptimeSec = runtimeBean.getUptime() / 1000;
        int processors = Runtime.getRuntime().availableProcessors();

        return MonitoringOverviewResponse.builder()
            .tenantId(tenantId)
            .totalRequests(totalRequests)
            .successfulRequests(successfulRequests)
            .error4xxCount(error4xx)
            .error5xxCount(error5xx)
            .timeoutCount(timeouts)
            .connectionFailureCount(connFailures)
            .successPercentage(Math.round(successPct * 100.0) / 100.0)
            .errorRatePercentage(Math.round(errorPct * 100.0) / 100.0)
            .requestsPerSec(Math.round(rps * 100.0) / 100.0)
            .avgLatencyMs(Math.round(avgLatency * 100.0) / 100.0)
            .p50LatencyMs(Math.round(p50 * 100.0) / 100.0)
            .p95LatencyMs(Math.round(p95 * 100.0) / 100.0)
            .p99LatencyMs(Math.round(p99 * 100.0) / 100.0)
            .totalWebsites(totalWebsites)
            .totalServers(totalServers)
            .healthyServers(healthy)
            .unhealthyServers(unhealthy)
            .unknownServers(unknown)
            .jvmHeapUsedBytes(heapUsed)
            .jvmHeapMaxBytes(heapMax)
            .jvmUptimeSeconds(uptimeSec)
            .availableProcessors(processors)
            .queryWindowStart(start)
            .queryWindowEnd(end)
            .build();
    }

    /**
     * Compute timeseries trend data points for a tenant.
     */
    @Transactional(readOnly = true)
    public List<TimeseriesDataPoint> getTimeseries(Long tenantId, Long websiteId, Integer minutesBack) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        if (websiteId != null) {
            tenantAccessValidator.verifyAndGetWebsite(tenantId, websiteId);
        }

        int minutes = (minutesBack != null && minutesBack > 0) ? minutesBack : 60;
        int maxMinutes = properties.getTelemetry().getMaxQueryWindowMinutes();
        if (minutes > maxMinutes) {
            minutes = maxMinutes;
        }

        Instant end = Instant.now();
        Instant start = end.minus(Duration.ofMinutes(minutes));

        List<TelemetryAggregate> rawAggregates;
        if (websiteId != null) {
            rawAggregates = telemetryAggregateRepository.findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
                tenantId, websiteId, start, end
            );
        } else {
            rawAggregates = telemetryAggregateRepository.findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(
                tenantId, start, end
            );
        }

        // Group by windowStart timestamp
        Map<Instant, List<TelemetryAggregate>> grouped = rawAggregates.stream()
            .collect(Collectors.groupingBy(TelemetryAggregate::getWindowStart, TreeMap::new, Collectors.toList()));

        List<TimeseriesDataPoint> points = new ArrayList<>();
        for (Map.Entry<Instant, List<TelemetryAggregate>> entry : grouped.entrySet()) {
            Instant ts = entry.getKey();
            List<TelemetryAggregate> aggs = entry.getValue();

            long total = aggs.stream().mapToLong(TelemetryAggregate::getTotalRequests).sum();
            long success = aggs.stream().mapToLong(TelemetryAggregate::getSuccessfulRequests).sum();
            long err4xx = aggs.stream().mapToLong(TelemetryAggregate::getError4xxCount).sum();
            long err5xx = aggs.stream().mapToLong(TelemetryAggregate::getError5xxCount).sum();
            long timeout = aggs.stream().mapToLong(TelemetryAggregate::getTimeoutCount).sum();
            long connFail = aggs.stream().mapToLong(TelemetryAggregate::getConnectionFailureCount).sum();
            double rps = aggs.stream().mapToDouble(TelemetryAggregate::getRequestsPerSec).sum();
            double avgLat = aggs.stream().mapToDouble(a -> a.getAvgLatencyMs() * a.getTotalRequests()).sum() / Math.max(1, total);
            double p95 = aggs.stream().mapToDouble(TelemetryAggregate::getP95LatencyMs).max().orElse(0.0);

            points.add(TimeseriesDataPoint.builder()
                .timestamp(ts)
                .totalRequests(total)
                .successfulRequests(success)
                .error4xxCount(err4xx)
                .error5xxCount(err5xx)
                .timeoutCount(timeout)
                .connectionFailureCount(connFail)
                .requestsPerSec(Math.round(rps * 100.0) / 100.0)
                .avgLatencyMs(Math.round(avgLat * 100.0) / 100.0)
                .p95LatencyMs(Math.round(p95 * 100.0) / 100.0)
                .build());
        }

        return points;
    }

    /**
     * Get per-backend monitoring details for a website under a tenant.
     */
    @Transactional(readOnly = true)
    public List<BackendServerMonitoringResponse> getWebsiteBackendMonitoring(Long tenantId, Long websiteId, Integer minutesBack) {
        Website website = tenantAccessValidator.verifyAndGetWebsite(tenantId, websiteId);
        List<BackendServer> servers = backendServerRepository.findByWebsite(website);

        int minutes = (minutesBack != null && minutesBack > 0) ? minutesBack : 60;
        Instant end = Instant.now();
        Instant start = end.minus(Duration.ofMinutes(minutes));

        List<BackendServerMonitoringResponse> result = new ArrayList<>();
        for (BackendServer server : servers) {
            List<TelemetryAggregate> aggs =
                telemetryAggregateRepository.findByTenantIdAndWebsiteIdAndBackendIdAndWindowStartBetweenOrderByWindowStartAsc(
                    tenantId, websiteId, server.getId(), start, end
                );

            long total = aggs.stream().mapToLong(TelemetryAggregate::getTotalRequests).sum();
            long error4xx = aggs.stream().mapToLong(TelemetryAggregate::getError4xxCount).sum();
            long error5xx = aggs.stream().mapToLong(TelemetryAggregate::getError5xxCount).sum();
            long errors = error4xx + error5xx;
            double errorPct = total > 0 ? ((double) errors / total) * 100.0 : 0.0;
            double avgLat = total > 0 ? (aggs.stream().mapToDouble(a -> a.getAvgLatencyMs() * a.getTotalRequests()).sum() / total) : 0.0;
            double p95 = aggs.stream().mapToDouble(TelemetryAggregate::getP95LatencyMs).max().orElse(0.0);

            int active = backendStateTracker.getActiveRequests(server.getId());
            HealthStatus health = backendStateTracker.getRuntimeHealth(server);

            Instant lastProbe = server.getLastHealthCheckAt();
            if (lastProbe == null && backendStateTracker.contains(server.getId())) {
                BackendRuntimeState runtimeState = backendStateTracker.getOrCreate(server);
                if (runtimeState.getLastProbeTime() != null) {
                    lastProbe = runtimeState.getLastProbeTime();
                }
            }

            result.add(BackendServerMonitoringResponse.builder()
                .id(server.getId())
                .name(server.getName())
                .host(server.getHost())
                .port(server.getPort())
                .weight(server.getWeight())
                .enabled(server.isEnabled())
                .healthStatus(health)
                .activeRequests(active)
                .totalRequests(total)
                .errorRequests(errors)
                .errorRatePercentage(Math.round(errorPct * 100.0) / 100.0)
                .avgLatencyMs(Math.round(avgLat * 100.0) / 100.0)
                .p95LatencyMs(Math.round(p95 * 100.0) / 100.0)
                .lastHealthCheckAt(lastProbe)
                .build());
        }

        return result;
    }

    /**
     * Get recent health state transitions for a tenant.
     */
    @Transactional(readOnly = true)
    public List<HealthEventResponse> getHealthEvents(Long tenantId, int limit) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        int pageLimit = Math.max(1, Math.min(limit, 100));

        List<HealthTransitionEvent> events =
            healthTransitionEventRepository.findByTenantIdOrderByTimestampDesc(tenantId, PageRequest.of(0, pageLimit));

        return events.stream().map(e -> HealthEventResponse.builder()
            .id(e.getId())
            .websiteId(e.getWebsiteId())
            .backendId(e.getBackendId())
            .backendName(e.getBackendName())
            .previousStatus(e.getPreviousStatus())
            .newStatus(e.getNewStatus())
            .reason(e.getReason())
            .timestamp(e.getTimestamp())
            .build()
        ).toList();
    }
}
