package com.smartlb.smartlb_ai.service.report;

import com.smartlb.smartlb_ai.dto.report.CreateReportRequest;
import com.smartlb.smartlb_ai.dto.report.ReportResponse;
import com.smartlb.smartlb_ai.entity.ReportJob;
import com.smartlb.smartlb_ai.enums.ReportFormat;
import com.smartlb.smartlb_ai.enums.ReportStatus;
import com.smartlb.smartlb_ai.enums.ReportType;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.*;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.availability.AvailabilityCalculationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ReportGenerationService & Generators Unit Tests")
class ReportGenerationServiceTest {

    @Mock
    private ReportJobRepository reportJobRepository;
    @Mock
    private TenantAccessValidator tenantAccessValidator;
    @Mock
    private TelemetryAggregateRepository telemetryAggregateRepository;
    @Mock
    private WebsiteRepository websiteRepository;
    @Mock
    private BackendServerRepository backendServerRepository;
    @Mock
    private SlaConfigurationRepository slaConfigurationRepository;
    @Mock
    private SlaEvaluationRepository slaEvaluationRepository;
    @Mock
    private SlaViolationRepository slaViolationRepository;
    @Mock
    private ScalingEventRepository scalingEventRepository;
    @Mock
    private IncidentRepository incidentRepository;
    @Mock
    private AvailabilityCalculationService availabilityCalculationService;

    private ReportGenerationService reportGenerationService;

    @BeforeEach
    void setUp() {
        reportGenerationService = new ReportGenerationService(
            reportJobRepository,
            tenantAccessValidator,
            telemetryAggregateRepository,
            websiteRepository,
            backendServerRepository,
            slaConfigurationRepository,
            slaEvaluationRepository,
            slaViolationRepository,
            scalingEventRepository,
            incidentRepository,
            availabilityCalculationService
        );
    }

    @Test
    @DisplayName("CsvReportGenerator produces RFC-4180 standard CSV bytes with metadata comments")
    void testCsvReportGenerator() {
        Instant start = Instant.parse("2026-11-12T00:00:00Z");
        Instant end = Instant.parse("2026-11-13T00:00:00Z");

        byte[] csv = CsvReportGenerator.generateCsv(
            "Test Daily Performance",
            10L,
            start,
            end,
            99.5,
            List.of("Metric", "Value", "Notes"),
            List.of(
                List.of("Requests", "1000", "Normal traffic"),
                List.of("Error Rate", "0.5%", "Within limit, no alerts")
            )
        );

        String text = new String(csv, StandardCharsets.UTF_8);
        assertThat(text).startsWith("# Report: Test Daily Performance");
        assertThat(text).contains("# Tenant ID: 10");
        assertThat(text).contains("# Data Completeness: 99.5%");
        assertThat(text).contains("Metric,Value,Notes");
        assertThat(text).contains("Requests,1000,Normal traffic");
        // Check escaping of cell with comma
        assertThat(text).contains("\"Within limit, no alerts\"");
    }

    @Test
    @DisplayName("PdfReportGenerator produces valid PDF 1.4 document bytes ending with %%EOF")
    void testPdfReportGenerator() {
        Instant start = Instant.parse("2026-11-12T00:00:00Z");
        Instant end = Instant.parse("2026-11-13T00:00:00Z");

        byte[] pdf = PdfReportGenerator.generatePdf(
            "SLA Compliance Report",
            10L,
            start,
            end,
            100.0,
            List.of("Target", "Actual", "Status"),
            List.of(
                List.of("99.9%", "99.95%", "COMPLIANT"),
                List.of("200ms", "120ms", "COMPLIANT")
            )
        );

        String header = new String(pdf, 0, 8, StandardCharsets.ISO_8859_1);
        assertThat(header).startsWith("%PDF-1.4");

        String tail = new String(pdf, pdf.length - 10, 10, StandardCharsets.ISO_8859_1);
        assertThat(tail).contains("%%EOF");
    }

    @Test
    @DisplayName("createReport generates completed CSV report and stores job")
    void testCreateReportCsv() {
        Instant now = Instant.now();
        Instant start = now.minusSeconds(86400);

        CreateReportRequest request = CreateReportRequest.builder()
            .reportType(ReportType.DAILY_PERFORMANCE)
            .format(ReportFormat.CSV)
            .periodStart(start)
            .periodEnd(now)
            .build();

        when(availabilityCalculationService.calculateAvailability(eq(10L), any(), any(), any(), any()))
            .thenReturn(new AvailabilityCalculationService.AvailabilityCalculationResult(
                86400, 0, 86400, 100.0, 0, 100, 0, 100.0
            ));

        when(telemetryAggregateRepository.findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(eq(10L), any(), any()))
            .thenReturn(Collections.emptyList());

        when(reportJobRepository.save(any(ReportJob.class))).thenAnswer(inv -> {
            ReportJob job = inv.getArgument(0);
            job.setId(500L);
            return job;
        });

        ReportResponse response = reportGenerationService.createReport(10L, request);

        assertThat(response.getId()).isEqualTo(500L);
        assertThat(response.getStatus()).isEqualTo(ReportStatus.COMPLETED);
        assertThat(response.getFormat()).isEqualTo(ReportFormat.CSV);
        assertThat(response.getDataCompletenessPct()).isEqualTo(100.0);

        verify(reportJobRepository).save(any(ReportJob.class));
    }

    @Test
    @DisplayName("downloadReport returns payload and prevents cross-tenant access")
    void testDownloadReportTenantIsolation() {
        byte[] fakeContent = "sample content".getBytes(StandardCharsets.UTF_8);
        ReportJob job = ReportJob.builder()
            .id(1L)
            .tenantId(10L)
            .format(ReportFormat.CSV)
            .fileName("report-test.csv")
            .fileContent(fakeContent)
            .build();

        when(reportJobRepository.findByIdAndTenantId(1L, 10L)).thenReturn(Optional.of(job));
        when(reportJobRepository.findByIdAndTenantId(1L, 99L)).thenReturn(Optional.empty());

        // Correct tenant
        var payload = reportGenerationService.downloadReport(10L, 1L);
        assertThat(payload.content()).isEqualTo(fakeContent);
        assertThat(payload.fileName()).isEqualTo("report-test.csv");
        assertThat(payload.contentType()).isEqualTo("text/csv");

        // Cross-tenant attempt
        assertThatThrownBy(() -> reportGenerationService.downloadReport(99L, 1L))
            .isInstanceOf(ResourceNotFoundException.class);
    }
}

