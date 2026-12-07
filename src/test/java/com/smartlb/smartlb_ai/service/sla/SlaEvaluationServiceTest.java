package com.smartlb.smartlb_ai.service.sla;

import com.smartlb.smartlb_ai.dto.sla.SlaComplianceResponse;
import com.smartlb.smartlb_ai.entity.SlaConfiguration;
import com.smartlb.smartlb_ai.entity.SlaEvaluation;
import com.smartlb.smartlb_ai.entity.SlaViolation;
import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import com.smartlb.smartlb_ai.enums.SlaStatus;
import com.smartlb.smartlb_ai.repository.SlaEvaluationRepository;
import com.smartlb.smartlb_ai.repository.SlaViolationRepository;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import com.smartlb.smartlb_ai.service.alert.AlertingService;
import com.smartlb.smartlb_ai.service.availability.AvailabilityCalculationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("SlaEvaluationService Unit Tests")
class SlaEvaluationServiceTest {

    @Mock
    private TelemetryAggregateRepository telemetryAggregateRepository;
    @Mock
    private SlaEvaluationRepository slaEvaluationRepository;
    @Mock
    private SlaViolationRepository slaViolationRepository;
    @Mock
    private AvailabilityCalculationService availabilityCalculationService;
    @Mock
    private AlertingService alertingService;

    private SlaEvaluationService slaEvaluationService;

    @BeforeEach
    void setUp() {
        slaEvaluationService = new SlaEvaluationService(
            telemetryAggregateRepository,
            slaEvaluationRepository,
            slaViolationRepository,
            availabilityCalculationService,
            alertingService
        );
    }

    @Test
    @DisplayName("evaluateSla returns COMPLIANT when all target objectives are met")
    void testEvaluateSlaCompliant() {
        SlaConfiguration sla = SlaConfiguration.builder()
            .id(1L)
            .tenantId(10L)
            .websiteId(100L)
            .name("High Performance SLA")
            .targetAvailabilityPct(99.9)
            .maxLatencyMs(250L)
            .targetLatencyPct(95.0)
            .maxErrorRatePct(1.0)
            .maxP95LatencyMs(200L)
            .measurementWindowHours(24)
            .build();

        Instant now = Instant.now();
        Instant start = now.minusSeconds(86400);

        when(availabilityCalculationService.calculateAvailability(eq(10L), eq(100L), any(), any(), any()))
            .thenReturn(new AvailabilityCalculationService.AvailabilityCalculationResult(
                86400, 0, 86400, 100.0, 0, 1000, 0, 100.0
            ));

        TelemetryAggregate agg = TelemetryAggregate.builder()
            .totalRequests(1000)
            .successfulRequests(995)
            .error5xxCount(5)
            .p50LatencyMs(40.0)
            .p95LatencyMs(120.0)
            .p99LatencyMs(180.0)
            .maxLatencyMs(220)
            .windowStart(start)
            .windowEnd(now)
            .build();

        when(telemetryAggregateRepository.findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
            eq(10L), eq(100L), any(), any()
        )).thenReturn(List.of(agg));

        SlaComplianceResponse response = slaEvaluationService.evaluateSla(sla, start, now);

        assertThat(response.getStatus()).isEqualTo(SlaStatus.COMPLIANT);
        assertThat(response.getActualAvailabilityPct()).isEqualTo(100.0);
        assertThat(response.getActualP95LatencyMs()).isEqualTo(120.0);
        assertThat(response.getActualErrorRatePct()).isEqualTo(0.5); // 5 / 1000 = 0.5%
        assertThat(response.getRemainingErrorBudgetPct()).isEqualTo(100.0);

        verify(slaEvaluationRepository).save(any(SlaEvaluation.class));
        verify(slaViolationRepository, never()).save(any());
        verify(alertingService, never()).createOrDeduplicateAlert(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("evaluateSla returns BREACHED and persists violation record when availability drops below target")
    void testEvaluateSlaAvailabilityBreach() {
        SlaConfiguration sla = SlaConfiguration.builder()
            .id(2L)
            .tenantId(10L)
            .websiteId(100L)
            .name("99.9% Uptime SLA")
            .targetAvailabilityPct(99.9)
            .maxLatencyMs(300L)
            .targetLatencyPct(95.0)
            .maxErrorRatePct(1.0)
            .measurementWindowHours(24)
            .build();

        Instant now = Instant.now();
        Instant start = now.minusSeconds(86400);

        // Actual availability 98.5% < 99.9%
        when(availabilityCalculationService.calculateAvailability(eq(10L), eq(100L), any(), any(), any()))
            .thenReturn(new AvailabilityCalculationService.AvailabilityCalculationResult(
                86400, 1296, 85104, 98.5, 2, 500, 10, 100.0
            ));

        TelemetryAggregate agg = TelemetryAggregate.builder()
            .totalRequests(500)
            .successfulRequests(495)
            .error5xxCount(2)
            .p50LatencyMs(30.0)
            .p95LatencyMs(80.0)
            .p99LatencyMs(120.0)
            .maxLatencyMs(150)
            .windowStart(start)
            .windowEnd(now)
            .build();

        when(telemetryAggregateRepository.findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
            eq(10L), eq(100L), any(), any()
        )).thenReturn(List.of(agg));

        SlaComplianceResponse response = slaEvaluationService.evaluateSla(sla, start, now);

        assertThat(response.getStatus()).isEqualTo(SlaStatus.BREACHED);
        assertThat(response.getActualAvailabilityPct()).isEqualTo(98.5);
        assertThat(response.getRemainingErrorBudgetPct()).isEqualTo(0.0);

        ArgumentCaptor<SlaViolation> violationCaptor = ArgumentCaptor.forClass(SlaViolation.class);
        verify(slaViolationRepository).save(violationCaptor.capture());
        SlaViolation recordedViolation = violationCaptor.getValue();

        assertThat(recordedViolation.getMetricName()).isEqualTo("AVAILABILITY");
        assertThat(recordedViolation.getActualValue()).isEqualTo(98.5);
        assertThat(recordedViolation.getTargetValue()).isEqualTo(99.9);
        assertThat(recordedViolation.getEvidenceSummary()).contains("Availability 98.50% below target 99.90%");

        // Alert triggered
        verify(alertingService).createOrDeduplicateAlert(
            eq(10L), eq(100L), eq(com.smartlb.smartlb_ai.enums.AlertType.SLA_BREACH), any(), any(), any(), any()
        );
    }

    @Test
    @DisplayName("evaluateSla returns INSUFFICIENT_DATA when zero telemetry was collected in window")
    void testEvaluateSlaInsufficientData() {
        SlaConfiguration sla = SlaConfiguration.builder()
            .id(3L)
            .tenantId(10L)
            .websiteId(100L)
            .name("Empty SLA")
            .targetAvailabilityPct(99.9)
            .maxLatencyMs(200L)
            .targetLatencyPct(95.0)
            .maxErrorRatePct(1.0)
            .measurementWindowHours(24)
            .build();

        when(availabilityCalculationService.calculateAvailability(eq(10L), eq(100L), any(), any(), any()))
            .thenReturn(new AvailabilityCalculationService.AvailabilityCalculationResult(
                86400, 0, 86400, 100.0, 0, 0, 0, 0.0
            ));

        when(telemetryAggregateRepository.findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
            eq(10L), eq(100L), any(), any()
        )).thenReturn(Collections.emptyList());

        SlaComplianceResponse response = slaEvaluationService.evaluateSla(sla, null, null);

        assertThat(response.getStatus()).isEqualTo(SlaStatus.INSUFFICIENT_DATA);
        verify(slaViolationRepository, never()).save(any());
    }
}

