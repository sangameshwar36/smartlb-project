package com.smartlb.smartlb_ai.service.analytics;

import com.smartlb.smartlb_ai.dto.analytics.AdminPlatformOverviewResponse;
import com.smartlb.smartlb_ai.dto.analytics.AdminTenantSummaryResponse;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.enums.AlertStatus;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.IncidentStatus;
import com.smartlb.smartlb_ai.enums.TenantStatus;
import com.smartlb.smartlb_ai.repository.*;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import com.smartlb.smartlb_ai.service.telemetry.MetricsCalculationHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminAnalyticsService {

    private final TenantRepository tenantRepository;
    private final WebsiteRepository websiteRepository;
    private final BackendServerRepository backendServerRepository;
    private final TelemetryAggregateRepository telemetryAggregateRepository;
    private final IncidentRepository incidentRepository;
    private final AlertRecordRepository alertRecordRepository;
    private final ScalingEventRepository scalingEventRepository;
    private final RecoveryExecutionRepository recoveryExecutionRepository;
    private final SlaEvaluationRepository slaEvaluationRepository;
    private final BackendStateTracker backendStateTracker;

    /**
     * Platform-wide aggregated operational health metrics.
     * Accessible strictly by system administrators.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public AdminPlatformOverviewResponse getPlatformOverview() {
        long totalTenants = tenantRepository.count();
        long activeTenants = tenantRepository.countByStatus(TenantStatus.ACTIVE);
        long totalWebsites = websiteRepository.count();
        long totalBackends = backendServerRepository.count();

        // Calculate live healthy/unhealthy backends across platform
        List<BackendServer> allServers = backendServerRepository.findAll();
        long healthy = 0;
        long unhealthy = 0;
        for (BackendServer s : allServers) {
            HealthStatus h = backendStateTracker.getRuntimeHealth(s);
            if (h == HealthStatus.HEALTHY) {
                healthy++;
            } else if (h == HealthStatus.UNHEALTHY) {
                unhealthy++;
            }
        }

        // Platform request volume across past 24 hours
        Instant end = Instant.now();
        Instant start = end.minus(Duration.ofHours(24));
        List<TelemetryAggregate> platformAggs = telemetryAggregateRepository.findByWindowStartBetweenOrderByWindowStartAsc(start, end);

        long totalRequests = 0L;
        long error5xx = 0L;
        long totalDowntimeAggs = 0L;

        for (TelemetryAggregate agg : platformAggs) {
            totalRequests += agg.getTotalRequests();
            error5xx += agg.getError5xxCount();
            if (agg.getTotalRequests() > 0 && agg.getSuccessfulRequests() == 0) {
                totalDowntimeAggs++;
            }
        }

        double rps = (double) totalRequests / 86400.0;
        double errorRatePct = totalRequests > 0 ? ((double) error5xx / (double) totalRequests) * 100.0 : 0.0;
        double availabilityPct = platformAggs.isEmpty() ? 100.0 :
            Math.max(0.0, 100.0 - (((double) totalDowntimeAggs / (double) Math.max(1, platformAggs.size())) * 100.0));

        long activeIncidents = incidentRepository.countByStatus(IncidentStatus.OPEN);
        long openAlerts = alertRecordRepository.countByStatus(AlertStatus.OPEN);
        long totalScalingEvents = scalingEventRepository.count();
        long totalRecoveryExecutions = recoveryExecutionRepository.count();

        // System runtime metrics
        Map<String, Object> systemMetrics = new LinkedHashMap<>();
        systemMetrics.put("jvmHeapUsedBytes", ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed());
        systemMetrics.put("jvmHeapMaxBytes", ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getMax());
        systemMetrics.put("jvmUptimeSeconds", ManagementFactory.getRuntimeMXBean().getUptime() / 1000L);
        systemMetrics.put("availableProcessors", Runtime.getRuntime().availableProcessors());
        systemMetrics.put("systemLoadAverage", ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage());

        return AdminPlatformOverviewResponse.builder()
            .totalTenants(totalTenants)
            .activeTenants(activeTenants)
            .totalWebsites(totalWebsites)
            .totalBackends(totalBackends)
            .healthyBackends(healthy)
            .unhealthyBackends(unhealthy)
            .totalRequests(totalRequests)
            .requestsPerSec(MetricsCalculationHelper.round2(rps))
            .platformErrorRatePct(MetricsCalculationHelper.round2(errorRatePct))
            .platformAvailabilityPct(MetricsCalculationHelper.round2(availabilityPct))
            .activeIncidents(activeIncidents)
            .openAlerts(openAlerts)
            .totalScalingEvents(totalScalingEvents)
            .totalRecoveryExecutions(totalRecoveryExecutions)
            .systemMetrics(systemMetrics)
            .build();
    }

    /**
     * Aggregated tenant summaries for platform administrators.
     * Sanitized to avoid exposing backend private IP addresses.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public List<AdminTenantSummaryResponse> getTenantSummaries() {
        List<Tenant> tenants = tenantRepository.findAll();
        Instant end = Instant.now();
        Instant start = end.minus(Duration.ofHours(24));

        List<AdminTenantSummaryResponse> summaries = new ArrayList<>();

        for (Tenant t : tenants) {
            int websiteCount = (int) websiteRepository.countByTenant(t);
            int backendCount = (int) backendServerRepository.countByWebsite_Tenant(t);

            List<TelemetryAggregate> tAggs = telemetryAggregateRepository.findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(
                t.getId(), start, end
            );

            long totalReq = 0L;
            long errorCount = 0L;
            double weightedLat = 0.0;

            for (TelemetryAggregate agg : tAggs) {
                totalReq += agg.getTotalRequests();
                errorCount += (agg.getError4xxCount() + agg.getError5xxCount());
                weightedLat += (agg.getAvgLatencyMs() * agg.getTotalRequests());
            }

            double rps = (double) totalReq / 86400.0;
            double errPct = totalReq > 0 ? ((double) errorCount / (double) totalReq) * 100.0 : 0.0;
            double avgLat = totalReq > 0 ? (weightedLat / (double) totalReq) : 0.0;
            double availPct = Math.max(0.0, 100.0 - errPct);

            String opStatus = (errPct > 10.0 || backendCount == 0) ? "DEGRADED" : "HEALTHY";

            // Latest SLA status if configured
            var latestSla = slaEvaluationRepository.findByTenantIdOrderByEvaluatedAtDesc(t.getId(), PageRequest.of(0, 1));
            String slaStatus = latestSla.hasContent() ? latestSla.getContent().get(0).getStatus().name() : "N/A";

            summaries.add(AdminTenantSummaryResponse.builder()
                .tenantId(t.getId())
                .tenantName(t.getName())
                .slug(t.getSlug())
                .plan("ENTERPRISE")
                .websiteCount(websiteCount)
                .backendCount(backendCount)
                .totalRequests(totalReq)
                .requestsPerSec(MetricsCalculationHelper.round2(rps))
                .errorRatePct(MetricsCalculationHelper.round2(errPct))
                .avgLatencyMs(MetricsCalculationHelper.round2(avgLat))
                .availabilityPct(MetricsCalculationHelper.round2(availPct))
                .operationalStatus(opStatus)
                .slaStatus(slaStatus)
                .build());
        }

        return summaries;
    }
}
