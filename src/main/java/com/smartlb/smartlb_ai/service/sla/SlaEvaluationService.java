package com.smartlb.smartlb_ai.service.sla;

import com.smartlb.smartlb_ai.dto.sla.SlaComplianceResponse;
import com.smartlb.smartlb_ai.dto.sla.SlaViolationResponse;
import com.smartlb.smartlb_ai.entity.SlaConfiguration;
import com.smartlb.smartlb_ai.entity.SlaEvaluation;
import com.smartlb.smartlb_ai.entity.SlaViolation;
import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import com.smartlb.smartlb_ai.enums.AlertSeverity;
import com.smartlb.smartlb_ai.enums.AlertType;
import com.smartlb.smartlb_ai.enums.SlaStatus;
import com.smartlb.smartlb_ai.repository.SlaEvaluationRepository;
import com.smartlb.smartlb_ai.repository.SlaViolationRepository;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import com.smartlb.smartlb_ai.service.alert.AlertingService;
import com.smartlb.smartlb_ai.service.availability.AvailabilityCalculationService;
import com.smartlb.smartlb_ai.service.telemetry.MetricsCalculationHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class SlaEvaluationService {

    private final TelemetryAggregateRepository telemetryAggregateRepository;
    private final SlaEvaluationRepository slaEvaluationRepository;
    private final SlaViolationRepository slaViolationRepository;
    private final AvailabilityCalculationService availabilityCalculationService;
    private final AlertingService alertingService;

    /**
     * Deterministic, verifiable evaluation of an SLA target across its configured window.
     */
    @Transactional
    public SlaComplianceResponse evaluateSla(SlaConfiguration sla, Instant windowStart, Instant windowEnd) {
        Instant end = windowEnd != null ? windowEnd : Instant.now();
        int hours = sla.getMeasurementWindowHours() != null && sla.getMeasurementWindowHours() > 0
            ? sla.getMeasurementWindowHours() : 24;
        Instant start = windowStart != null ? windowStart : end.minus(Duration.ofHours(hours));

        // 1. Calculate uptime / downtime availability
        var availResult = availabilityCalculationService.calculateAvailability(
            sla.getTenantId(), sla.getWebsiteId(), start, end, com.smartlb.smartlb_ai.enums.ServiceType.WEBSITE
        );
        double actualAvailabilityPct = availResult.availabilityPct();
        long downtimeSeconds = availResult.downtimeSeconds();

        // 2. Fetch telemetry aggregates in measurement window
        List<TelemetryAggregate> aggregates;
        if (sla.getWebsiteId() != null) {
            aggregates = telemetryAggregateRepository.findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
                sla.getTenantId(), sla.getWebsiteId(), start, end
            );
        } else {
            aggregates = telemetryAggregateRepository.findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(
                sla.getTenantId(), start, end
            );
        }

        long totalRequests = 0L;
        long failedRequests = 0L;
        long error5xx = 0L;

        for (TelemetryAggregate agg : aggregates) {
            totalRequests += agg.getTotalRequests();
            error5xx += agg.getError5xxCount();
            failedRequests += (agg.getError4xxCount() + agg.getError5xxCount() + agg.getTimeoutCount() + agg.getConnectionFailureCount());
        }

        // 3. Percentiles and compliance
        var percentiles = MetricsCalculationHelper.calculatePercentilesFromAggregates(aggregates);
        double p95 = percentiles.p95();
        double p99 = percentiles.p99();

        double errorRatePct = totalRequests > 0 ? ((double) error5xx / (double) totalRequests) * 100.0 : 0.0;
        errorRatePct = MetricsCalculationHelper.round2(errorRatePct);

        // Estimate percentage of requests meeting maxLatencyMs
        double latencyCompliancePct = 100.0;
        if (totalRequests > 0 && sla.getMaxLatencyMs() != null) {
            if (percentiles.max() <= sla.getMaxLatencyMs()) {
                latencyCompliancePct = 100.0;
            } else if (p99 <= sla.getMaxLatencyMs()) {
                latencyCompliancePct = 99.0;
            } else if (p95 <= sla.getMaxLatencyMs()) {
                latencyCompliancePct = 95.0;
            } else if (percentiles.p50() <= sla.getMaxLatencyMs()) {
                latencyCompliancePct = 75.0;
            } else {
                latencyCompliancePct = 40.0;
            }
        }

        // 4. Determine status and record violations
        List<SlaViolation> violations = new ArrayList<>();
        SlaStatus status;

        if (totalRequests == 0 && aggregates.isEmpty() && availResult.probeCount() == 0) {
            status = SlaStatus.INSUFFICIENT_DATA;
        } else {
            boolean breached = false;
            boolean atRisk = false;

            // Availability Check
            if (actualAvailabilityPct < sla.getTargetAvailabilityPct()) {
                breached = true;
                violations.add(createViolation(sla, "AVAILABILITY", actualAvailabilityPct, sla.getTargetAvailabilityPct(),
                    start, end, String.format("Availability %.2f%% below target %.2f%% (Downtime: %d seconds)",
                        actualAvailabilityPct, sla.getTargetAvailabilityPct(), downtimeSeconds)));
            } else if (actualAvailabilityPct < sla.getTargetAvailabilityPct() + 0.05) {
                atRisk = true;
            }

            // Error Rate Check
            if (errorRatePct > sla.getMaxErrorRatePct()) {
                breached = true;
                violations.add(createViolation(sla, "ERROR_RATE", errorRatePct, sla.getMaxErrorRatePct(),
                    start, end, String.format("HTTP 5xx error rate %.2f%% exceeded target threshold %.2f%% (%d error requests)",
                        errorRatePct, sla.getMaxErrorRatePct(), error5xx)));
            } else if (errorRatePct > sla.getMaxErrorRatePct() * 0.8) {
                atRisk = true;
            }

            // Latency Compliance Check
            if (latencyCompliancePct < sla.getTargetLatencyPct()) {
                breached = true;
                violations.add(createViolation(sla, "LATENCY_COMPLIANCE", latencyCompliancePct, sla.getTargetLatencyPct(),
                    start, end, String.format("Latency compliance %.1f%% below target %.1f%% under %d ms",
                        latencyCompliancePct, sla.getTargetLatencyPct(), sla.getMaxLatencyMs())));
            } else if (latencyCompliancePct < sla.getTargetLatencyPct() + 2.0) {
                atRisk = true;
            }

            // P95 Latency Objective Check
            if (sla.getMaxP95LatencyMs() != null && p95 > sla.getMaxP95LatencyMs()) {
                breached = true;
                violations.add(createViolation(sla, "P95_LATENCY", p95, (double) sla.getMaxP95LatencyMs(),
                    start, end, String.format("Observed P95 latency %.1f ms exceeded maximum objective %d ms",
                        p95, sla.getMaxP95LatencyMs())));
            }

            // P99 Latency Objective Check
            if (sla.getMaxP99LatencyMs() != null && p99 > sla.getMaxP99LatencyMs()) {
                breached = true;
                violations.add(createViolation(sla, "P99_LATENCY", p99, (double) sla.getMaxP99LatencyMs(),
                    start, end, String.format("Observed P99 latency %.1f ms exceeded maximum objective %d ms",
                        p99, sla.getMaxP99LatencyMs())));
            }

            if (breached) {
                status = SlaStatus.BREACHED;
            } else if (atRisk) {
                status = SlaStatus.AT_RISK;
            } else {
                status = SlaStatus.COMPLIANT;
            }
        }

        // 5. Remaining error budget
        double remainingErrorBudget = MetricsCalculationHelper.calculateRemainingErrorBudget(
            sla.getTargetAvailabilityPct(), actualAvailabilityPct
        );

        // 6. Persist violations and alerts
        for (SlaViolation v : violations) {
            slaViolationRepository.save(v);
            alertingService.createOrDeduplicateAlert(
                sla.getTenantId(),
                sla.getWebsiteId(),
                AlertType.SLA_BREACH,
                AlertSeverity.CRITICAL,
                "SLA Breach: " + sla.getName() + " (" + v.getMetricName() + ")",
                v.getEvidenceSummary(),
                String.format("SLA_BREACH:%d:%d:%s", sla.getTenantId(), sla.getId(), v.getMetricName())
            );
        }

        if (status == SlaStatus.AT_RISK) {
            alertingService.createOrDeduplicateAlert(
                sla.getTenantId(),
                sla.getWebsiteId(),
                AlertType.SLA_AT_RISK,
                AlertSeverity.WARNING,
                "SLA At Risk: " + sla.getName(),
                String.format("SLA %s is at risk: Remaining error budget is %.1f%%", sla.getName(), remainingErrorBudget),
                String.format("SLA_AT_RISK:%d:%d", sla.getTenantId(), sla.getId())
            );
        }

        String summary = String.format(
            "Evaluation: %s. Availability: %.2f%% (Target: %.2f%%). Error Rate: %.2f%% (Max: %.2f%%). P95: %.1fms. Budget Left: %.1f%%",
            status, actualAvailabilityPct, sla.getTargetAvailabilityPct(), errorRatePct, sla.getMaxErrorRatePct(), p95, remainingErrorBudget
        );

        SlaEvaluation evaluation = SlaEvaluation.builder()
            .slaConfigId(sla.getId())
            .tenantId(sla.getTenantId())
            .websiteId(sla.getWebsiteId())
            .windowStart(start)
            .windowEnd(end)
            .status(status)
            .availabilityPct(actualAvailabilityPct)
            .p95LatencyMs(p95)
            .p99LatencyMs(p99)
            .errorRatePct(errorRatePct)
            .latencyCompliancePct(latencyCompliancePct)
            .totalRequests(totalRequests)
            .failedRequests(failedRequests)
            .downtimeSeconds(downtimeSeconds)
            .remainingErrorBudgetPct(remainingErrorBudget)
            .complianceSummary(summary)
            .evaluatedAt(Instant.now())
            .build();

        slaEvaluationRepository.save(evaluation);

        List<SlaViolationResponse> violationResponses = violations.stream().map(v -> SlaViolationResponse.builder()
            .id(v.getId())
            .slaConfigId(v.getSlaConfigId())
            .tenantId(v.getTenantId())
            .websiteId(v.getWebsiteId())
            .metricName(v.getMetricName())
            .actualValue(v.getActualValue())
            .targetValue(v.getTargetValue())
            .severity(v.getSeverity())
            .violationStart(v.getViolationStart())
            .violationEnd(v.getViolationEnd())
            .evidenceSummary(v.getEvidenceSummary())
            .createdAt(v.getCreatedAt())
            .build()
        ).toList();

        return SlaComplianceResponse.builder()
            .slaConfigId(sla.getId())
            .tenantId(sla.getTenantId())
            .websiteId(sla.getWebsiteId())
            .slaName(sla.getName())
            .status(status)
            .windowStart(start)
            .windowEnd(end)
            .targetAvailabilityPct(sla.getTargetAvailabilityPct())
            .actualAvailabilityPct(actualAvailabilityPct)
            .targetLatencyMs(sla.getMaxLatencyMs())
            .targetLatencyCompliancePct(sla.getTargetLatencyPct())
            .actualLatencyCompliancePct(latencyCompliancePct)
            .maxErrorRatePct(sla.getMaxErrorRatePct())
            .actualErrorRatePct(errorRatePct)
            .maxP95LatencyMs(sla.getMaxP95LatencyMs())
            .actualP95LatencyMs(p95)
            .maxP99LatencyMs(sla.getMaxP99LatencyMs())
            .actualP99LatencyMs(p99)
            .totalRequests(totalRequests)
            .failedRequests(failedRequests)
            .downtimeSeconds(downtimeSeconds)
            .remainingErrorBudgetPct(remainingErrorBudget)
            .complianceSummary(summary)
            .evaluatedAt(evaluation.getEvaluatedAt())
            .recentViolations(violationResponses)
            .build();
    }

    private SlaViolation createViolation(
        SlaConfiguration sla,
        String metricName,
        double actual,
        double target,
        Instant start,
        Instant end,
        String evidence
    ) {
        return SlaViolation.builder()
            .slaConfigId(sla.getId())
            .tenantId(sla.getTenantId())
            .websiteId(sla.getWebsiteId())
            .metricName(metricName)
            .actualValue(actual)
            .targetValue(target)
            .severity(AlertSeverity.CRITICAL)
            .violationStart(start)
            .violationEnd(end)
            .evidenceSummary(evidence)
            .build();
    }

    @Transactional(readOnly = true)
    public List<SlaViolationResponse> getViolations(Long slaConfigId, int limit) {
        return slaViolationRepository.findBySlaConfigIdOrderByCreatedAtDesc(slaConfigId, PageRequest.of(0, Math.min(limit, 100)))
            .map(v -> SlaViolationResponse.builder()
                .id(v.getId())
                .slaConfigId(v.getSlaConfigId())
                .tenantId(v.getTenantId())
                .websiteId(v.getWebsiteId())
                .metricName(v.getMetricName())
                .actualValue(v.getActualValue())
                .targetValue(v.getTargetValue())
                .severity(v.getSeverity())
                .violationStart(v.getViolationStart())
                .violationEnd(v.getViolationEnd())
                .evidenceSummary(v.getEvidenceSummary())
                .createdAt(v.getCreatedAt())
                .build()
            ).getContent();
    }
}

