package com.smartlb.smartlb_ai.service.observability;

import com.smartlb.smartlb_ai.entity.SlaConfiguration;
import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import com.smartlb.smartlb_ai.enums.AlertSeverity;
import com.smartlb.smartlb_ai.enums.AlertType;
import com.smartlb.smartlb_ai.enums.ServiceType;
import com.smartlb.smartlb_ai.repository.SlaConfigurationRepository;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import com.smartlb.smartlb_ai.service.alert.AlertingService;
import com.smartlb.smartlb_ai.service.availability.AvailabilityCalculationService;
import com.smartlb.smartlb_ai.service.telemetry.MetricsCalculationHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Site Reliability Engineering (SRE) Service Level Objective (SLO) & Error Budget Engine.
 * Computes SLI compliance, remaining error budget, and budget burn rates from real telemetry.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SloEngineService {

    private final SlaConfigurationRepository slaConfigurationRepository;
    private final TelemetryAggregateRepository telemetryAggregateRepository;
    private final AvailabilityCalculationService availabilityCalculationService;
    private final AlertingService alertingService;

    /**
     * Evaluates all active SLOs for a tenant.
     */
    public List<SloStatusResponse> evaluateTenantSlos(Long tenantId, Integer windowHours) {
        int hours = (windowHours != null && windowHours > 0) ? windowHours : 24;
        Instant now = Instant.now();
        Instant start = now.minus(Duration.ofHours(hours));

        List<SlaConfiguration> configs = (tenantId != null)
            ? slaConfigurationRepository.findByTenantId(tenantId)
            : slaConfigurationRepository.findAll();

        List<SloStatusResponse> results = new ArrayList<>();

        for (SlaConfiguration config : configs) {
            if (!config.isEnabled()) continue;
            results.add(calculateAvailabilitySlo(config, start, now));

            if (config.getMaxP95LatencyMs() != null && config.getMaxP95LatencyMs() > 0) {
                results.add(calculateLatencySlo(config, start, now));
            }
        }

        return results;
    }

    /**
     * Calculates Availability SLO, Error Budget Remaining, and Burn Rate.
     */
    public SloStatusResponse calculateAvailabilitySlo(SlaConfiguration config, Instant start, Instant end) {
        double targetAvailability = config.getTargetAvailabilityPct() != null ? config.getTargetAvailabilityPct() : 99.9;
        double permittedErrorRate = Math.max(0.0001, (100.0 - targetAvailability) / 100.0);

        var availResult = availabilityCalculationService.calculateAvailability(
            config.getTenantId(), config.getWebsiteId(), start, end, ServiceType.WEBSITE
        );
        double actualAvailability = availResult.availabilityPct();

        List<TelemetryAggregate> aggregates = (config.getWebsiteId() != null)
            ? telemetryAggregateRepository.findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
                config.getTenantId(), config.getWebsiteId(), start, end)
            : telemetryAggregateRepository.findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(
                config.getTenantId(), start, end);

        long totalRequests = aggregates.stream().mapToLong(TelemetryAggregate::getTotalRequests).sum();
        long failedRequests = aggregates.stream().mapToLong(a -> a.getError4xxCount() + a.getError5xxCount()).sum();

        double permittedFailed = Math.max(1.0, totalRequests * permittedErrorRate);
        double remainingBudgetPct;
        double burnRate;

        if (totalRequests > 0) {
            remainingBudgetPct = Math.max(0.0, Math.min(100.0, ((permittedFailed - failedRequests) / permittedFailed) * 100.0));
            double actualErrorRate = (double) failedRequests / totalRequests;
            burnRate = actualErrorRate / permittedErrorRate;
        } else {
            // If no requests, availability error budget is derived from uptime seconds
            long windowSeconds = Duration.between(start, end).toSeconds();
            long permittedDowntimeSeconds = (long) (windowSeconds * permittedErrorRate);
            long downtime = availResult.downtimeSeconds();
            remainingBudgetPct = Math.max(0.0, Math.min(100.0, ((permittedDowntimeSeconds - downtime) / (double) Math.max(1, permittedDowntimeSeconds)) * 100.0));
            burnRate = downtime > 0 ? (downtime / (double) Math.max(1, permittedDowntimeSeconds)) : 0.0;
        }

        String status;
        if (remainingBudgetPct <= 0.0 || actualAvailability < targetAvailability) {
            status = "BREACHED";
        } else if (remainingBudgetPct < 25.0 || burnRate > 1.0) {
            status = "AT_RISK";
        } else {
            status = "HEALTHY";
        }

        // Trigger notification if error budget is rapidly burning
        if ("AT_RISK".equals(status) || "BREACHED".equals(status)) {
            String dedupKey = "slo-breach-" + config.getId() + "-" + (start.toEpochMilli() / 3600000);
            alertingService.createOrDeduplicateAlert(
                config.getTenantId(),
                config.getWebsiteId(),
                AlertType.SLA_BREACH,
                "BREACHED".equals(status) ? AlertSeverity.CRITICAL : AlertSeverity.WARNING,
                "SLO Error Budget Exhaustion: " + config.getName(),
                String.format("SLO '%s' status is %s. Remaining budget: %.1f%%, Burn Rate: %.2fx",
                    config.getName(), status, remainingBudgetPct, burnRate),
                dedupKey
            );
        }

        return SloStatusResponse.builder()
            .sloId(config.getId())
            .name(config.getName() + " [Availability]")
            .tenantId(config.getTenantId())
            .websiteId(config.getWebsiteId())
            .sliType("AVAILABILITY")
            .targetValue(targetAvailability)
            .currentValue(actualAvailability)
            .compliant(actualAvailability >= targetAvailability)
            .totalEvents(totalRequests)
            .failedEvents(failedRequests)
            .permittedErrorRate(permittedErrorRate)
            .remainingErrorBudgetPct(remainingBudgetPct)
            .burnRate(burnRate)
            .status(status)
            .windowStart(start)
            .windowEnd(end)
            .build();
    }

    /**
     * Calculates Latency P95 SLO.
     */
    public SloStatusResponse calculateLatencySlo(SlaConfiguration config, Instant start, Instant end) {
        double targetP95 = config.getMaxP95LatencyMs().doubleValue();

        List<TelemetryAggregate> aggregates = (config.getWebsiteId() != null)
            ? telemetryAggregateRepository.findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
                config.getTenantId(), config.getWebsiteId(), start, end)
            : telemetryAggregateRepository.findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(
                config.getTenantId(), start, end);

        long totalRequests = aggregates.stream().mapToLong(TelemetryAggregate::getTotalRequests).sum();
        double measuredP95 = MetricsCalculationHelper.calculatePercentilesFromAggregates(aggregates).p95();

        boolean compliant = measuredP95 <= targetP95;
        double burnRate = targetP95 > 0 ? (measuredP95 / targetP95) : 1.0;
        double budgetRemaining = Math.max(0.0, Math.min(100.0, (1.0 - Math.max(0.0, (measuredP95 - targetP95) / targetP95)) * 100.0));

        String status = compliant ? (burnRate > 0.85 ? "AT_RISK" : "HEALTHY") : "BREACHED";

        return SloStatusResponse.builder()
            .sloId(config.getId())
            .name(config.getName() + " [P95 Latency]")
            .tenantId(config.getTenantId())
            .websiteId(config.getWebsiteId())
            .sliType("LATENCY_P95")
            .targetValue(targetP95)
            .currentValue(measuredP95)
            .compliant(compliant)
            .totalEvents(totalRequests)
            .failedEvents(compliant ? 0 : 1)
            .permittedErrorRate(0.05)
            .remainingErrorBudgetPct(budgetRemaining)
            .burnRate(burnRate)
            .status(status)
            .windowStart(start)
            .windowEnd(end)
            .build();
    }
}
