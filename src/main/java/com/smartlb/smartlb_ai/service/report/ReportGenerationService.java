package com.smartlb.smartlb_ai.service.report;

import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.report.CreateReportRequest;
import com.smartlb.smartlb_ai.dto.report.ReportResponse;
import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.ReportFormat;
import com.smartlb.smartlb_ai.enums.ReportStatus;
import com.smartlb.smartlb_ai.enums.ReportType;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.*;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.availability.AvailabilityCalculationService;
import com.smartlb.smartlb_ai.service.telemetry.MetricsCalculationHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReportGenerationService {

    private final ReportJobRepository reportJobRepository;
    private final TenantAccessValidator tenantAccessValidator;
    private final TelemetryAggregateRepository telemetryAggregateRepository;
    private final WebsiteRepository websiteRepository;
    private final BackendServerRepository backendServerRepository;
    private final SlaConfigurationRepository slaConfigurationRepository;
    private final SlaEvaluationRepository slaEvaluationRepository;
    private final SlaViolationRepository slaViolationRepository;
    private final ScalingEventRepository scalingEventRepository;
    private final IncidentRepository incidentRepository;
    private final AvailabilityCalculationService availabilityCalculationService;

    public record ReportDownloadPayload(byte[] content, String fileName, String contentType) {}

    @Transactional
    public ReportResponse createReport(Long tenantId, CreateReportRequest request) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        if (request.getWebsiteId() != null) {
            tenantAccessValidator.verifyAndGetWebsite(tenantId, request.getWebsiteId());
        }

        Instant end = request.getPeriodEnd() != null ? request.getPeriodEnd() : Instant.now();
        Instant start = request.getPeriodStart();
        if (start == null) {
            start = switch (request.getReportType()) {
                case DAILY_PERFORMANCE -> end.minus(Duration.ofHours(24));
                case WEEKLY_PERFORMANCE -> end.minus(Duration.ofDays(7));
                case MONTHLY_PERFORMANCE, SLA_COMPLIANCE -> end.minus(Duration.ofDays(30));
                default -> end.minus(Duration.ofHours(24));
            };
        }

        String title = request.getTitle() != null && !request.getTitle().isBlank()
            ? request.getTitle().trim()
            : formatDefaultTitle(request.getReportType(), request.getWebsiteId());

        String extension = request.getFormat() == ReportFormat.PDF ? "pdf" : "csv";
        String fileName = String.format("report-%s-%d.%s", request.getReportType().name().toLowerCase(), System.currentTimeMillis(), extension);

        // Build report data
        ReportData data = compileReportData(tenantId, request.getWebsiteId(), request.getReportType(), start, end);

        // Generate content
        byte[] content;
        if (request.getFormat() == ReportFormat.PDF) {
            content = PdfReportGenerator.generatePdf(
                title, tenantId, start, end, data.dataCompletenessPct, data.headers, data.rows
            );
        } else {
            content = CsvReportGenerator.generateCsv(
                title, tenantId, start, end, data.dataCompletenessPct, data.headers, data.rows
            );
        }

        ReportJob job = ReportJob.builder()
            .tenantId(tenantId)
            .websiteId(request.getWebsiteId())
            .reportType(request.getReportType())
            .format(request.getFormat())
            .status(ReportStatus.COMPLETED)
            .title(title)
            .fileName(fileName)
            .periodStart(start)
            .periodEnd(end)
            .dataCompletenessPct(data.dataCompletenessPct)
            .fileContent(content)
            .completedAt(Instant.now())
            .build();

        ReportJob saved = reportJobRepository.save(job);
        log.info("Report generated: id={}, tenantId={}, type={}, format={}", saved.getId(), tenantId, request.getReportType(), request.getFormat());

        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReportResponse> getReports(Long tenantId, Pageable pageable) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        Page<ReportJob> page = reportJobRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, pageable);
        return PageResponse.of(page.map(this::mapToResponse));
    }

    @Transactional(readOnly = true)
    public ReportResponse getReport(Long tenantId, Long reportId) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        ReportJob job = reportJobRepository.findByIdAndTenantId(reportId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Report not found with id: " + reportId));
        return mapToResponse(job);
    }

    @Transactional(readOnly = true)
    public ReportDownloadPayload downloadReport(Long tenantId, Long reportId) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        ReportJob job = reportJobRepository.findByIdAndTenantId(reportId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Report not found with id: " + reportId));

        String contentType = job.getFormat() == ReportFormat.PDF ? "application/pdf" : "text/csv";
        return new ReportDownloadPayload(job.getFileContent(), job.getFileName(), contentType);
    }

    private record ReportData(List<String> headers, List<List<String>> rows, double dataCompletenessPct) {}

    private ReportData compileReportData(Long tenantId, Long websiteId, ReportType type, Instant start, Instant end) {
        List<String> headers = new ArrayList<>();
        List<List<String>> rows = new ArrayList<>();
        double completeness = 100.0;

        switch (type) {
            case SLA_COMPLIANCE -> {
                headers = List.of("SLA Name", "Target Avail", "Actual Avail", "Target Latency", "Actual P95", "Max Error%", "Actual Error%", "Status");
                List<SlaConfiguration> slas = websiteId != null
                    ? slaConfigurationRepository.findByTenantIdAndWebsiteId(tenantId, websiteId)
                    : slaConfigurationRepository.findByTenantId(tenantId);

                for (SlaConfiguration sla : slas) {
                    var latest = slaEvaluationRepository.findFirstBySlaConfigIdOrderByEvaluatedAtDesc(sla.getId());
                    rows.add(List.of(
                        sla.getName(),
                        sla.getTargetAvailabilityPct() + "%",
                        latest.map(e -> String.format("%.2f%%", e.getAvailabilityPct())).orElse("N/A"),
                        sla.getMaxLatencyMs() + "ms",
                        latest.map(e -> String.format("%.1fms", e.getP95LatencyMs())).orElse("N/A"),
                        sla.getMaxErrorRatePct() + "%",
                        latest.map(e -> String.format("%.2f%%", e.getErrorRatePct())).orElse("N/A"),
                        latest.map(e -> e.getStatus().name()).orElse("INSUFFICIENT_DATA")
                    ));
                }
            }
            case BACKEND_PERFORMANCE -> {
                headers = List.of("Backend ID", "Name", "Host:Port", "Total Req", "Avg Latency", "P95 Latency", "Errors", "Error Rate%");
                List<TelemetryAggregate> aggs = queryAggregates(tenantId, websiteId, start, end);
                var byBackend = aggs.stream().collect(java.util.stream.Collectors.groupingBy(TelemetryAggregate::getBackendId));

                for (var entry : byBackend.entrySet()) {
                    Long bId = entry.getKey();
                    var bList = entry.getValue();
                    long total = bList.stream().mapToLong(TelemetryAggregate::getTotalRequests).sum();
                    long errs = bList.stream().mapToLong(a -> a.getError4xxCount() + a.getError5xxCount()).sum();
                    double avgLat = total > 0 ? (bList.stream().mapToDouble(a -> a.getAvgLatencyMs() * a.getTotalRequests()).sum() / (double) total) : 0.0;
                    var p = MetricsCalculationHelper.calculatePercentilesFromAggregates(bList);
                    double errPct = total > 0 ? ((double) errs / (double) total) * 100.0 : 0.0;

                    var sOpt = backendServerRepository.findById(bId);
                    String name = sOpt.map(BackendServer::getName).orElse("Backend-" + bId);
                    String hostPort = sOpt.map(s -> s.getHost() + ":" + s.getPort()).orElse("unknown");

                    rows.add(List.of(
                        String.valueOf(bId),
                        name,
                        hostPort,
                        String.valueOf(total),
                        String.format("%.1f ms", avgLat),
                        String.format("%.1f ms", p.p95()),
                        String.valueOf(errs),
                        String.format("%.2f%%", errPct)
                    ));
                }
            }
            case INFRASTRUCTURE_SCALING -> {
                headers = List.of("Event ID", "Website ID", "Previous", "Target", "Final", "Trigger", "Status", "Reason");
                List<ScalingEvent> events = websiteId != null
                    ? scalingEventRepository.findByWebsiteIdOrderByCreatedAtDesc(websiteId, PageRequest.of(0, 50)).getContent()
                    : scalingEventRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, PageRequest.of(0, 50)).getContent();

                for (ScalingEvent e : events) {
                    rows.add(List.of(
                        String.valueOf(e.getId()),
                        String.valueOf(e.getWebsiteId()),
                        String.valueOf(e.getPreviousReplicas()),
                        String.valueOf(e.getTargetReplicas()),
                        String.valueOf(e.getFinalReplicas() != null ? e.getFinalReplicas() : e.getTargetReplicas()),
                        e.getTriggerType().name(),
                        e.getStatus().name(),
                        e.getDecisionReason() != null ? e.getDecisionReason() : "N/A"
                    ));
                }
            }
            case INCIDENT_RECOVERY -> {
                headers = List.of("Incident ID", "Title", "Category", "Severity", "Status", "Created At", "Resolved At");
                List<Incident> incidents = incidentRepository.findByTenantIdAndCreatedAtAfter(tenantId, start);
                for (Incident inc : incidents) {
                    if (websiteId != null && !websiteId.equals(inc.getWebsiteId())) continue;
                    rows.add(List.of(
                        String.valueOf(inc.getId()),
                        inc.getTitle(),
                        inc.getCategory().name(),
                        inc.getSeverity().name(),
                        inc.getStatus().name(),
                        inc.getCreatedAt().toString(),
                        inc.getResolvedAt() != null ? inc.getResolvedAt().toString() : "Unresolved"
                    ));
                }
            }
            default -> { // DAILY, WEEKLY, MONTHLY, WEBSITE_TRAFFIC
                headers = List.of("Timestamp", "Total Req", "Success 2xx", "Error 4xx", "Error 5xx", "RPS", "Avg Latency", "P95 Latency");
                List<TelemetryAggregate> aggs = queryAggregates(tenantId, websiteId, start, end);
                var byTime = aggs.stream().collect(java.util.stream.Collectors.groupingBy(
                    TelemetryAggregate::getWindowStart, java.util.TreeMap::new, java.util.stream.Collectors.toList()
                ));

                for (var entry : byTime.entrySet()) {
                    Instant ts = entry.getKey();
                    var wList = entry.getValue();
                    long total = wList.stream().mapToLong(TelemetryAggregate::getTotalRequests).sum();
                    long success = wList.stream().mapToLong(TelemetryAggregate::getSuccessfulRequests).sum();
                    long e4xx = wList.stream().mapToLong(TelemetryAggregate::getError4xxCount).sum();
                    long e5xx = wList.stream().mapToLong(TelemetryAggregate::getError5xxCount).sum();
                    double rps = wList.stream().mapToDouble(TelemetryAggregate::getRequestsPerSec).sum();
                    double avgLat = wList.stream().mapToDouble(a -> a.getAvgLatencyMs() * a.getTotalRequests()).sum() / Math.max(1, total);
                    double p95 = wList.stream().mapToDouble(TelemetryAggregate::getP95LatencyMs).max().orElse(0.0);

                    rows.add(List.of(
                        ts.toString(),
                        String.valueOf(total),
                        String.valueOf(success),
                        String.valueOf(e4xx),
                        String.valueOf(e5xx),
                        String.format("%.2f", rps),
                        String.format("%.1f ms", avgLat),
                        String.format("%.1f ms", p95)
                    ));
                }
            }
        }

        var avail = availabilityCalculationService.calculateAvailability(
            tenantId, websiteId, start, end, com.smartlb.smartlb_ai.enums.ServiceType.WEBSITE
        );
        completeness = avail.dataCompletenessPct();

        return new ReportData(headers, rows, completeness);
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

    private String formatDefaultTitle(ReportType type, Long websiteId) {
        String base = switch (type) {
            case DAILY_PERFORMANCE -> "Daily Performance Report";
            case WEEKLY_PERFORMANCE -> "Weekly Performance Report";
            case MONTHLY_PERFORMANCE -> "Monthly Performance Report";
            case SLA_COMPLIANCE -> "SLA Compliance Audit Report";
            case WEBSITE_TRAFFIC -> "Website Traffic & Status Report";
            case BACKEND_PERFORMANCE -> "Backend Capacity & Latency Report";
            case INFRASTRUCTURE_SCALING -> "Infrastructure Auto-Scaling Audit";
            case INCIDENT_RECOVERY -> "Operational Incident & Recovery Report";
        };
        return websiteId != null ? base + " (Website #" + websiteId + ")" : base;
    }

    public ReportResponse mapToResponse(ReportJob job) {
        return ReportResponse.builder()
            .id(job.getId())
            .tenantId(job.getTenantId())
            .websiteId(job.getWebsiteId())
            .reportType(job.getReportType())
            .format(job.getFormat())
            .status(job.getStatus())
            .title(job.getTitle())
            .fileName(job.getFileName())
            .periodStart(job.getPeriodStart())
            .periodEnd(job.getPeriodEnd())
            .dataCompletenessPct(job.getDataCompletenessPct())
            .errorMessage(job.getErrorMessage())
            .createdAt(job.getCreatedAt())
            .completedAt(job.getCompletedAt())
            .build();
    }
}
