package com.smartlb.smartlb_ai.service.observability;

import com.smartlb.smartlb_ai.entity.SlaConfiguration;
import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import com.smartlb.smartlb_ai.enums.ServiceType;
import com.smartlb.smartlb_ai.repository.SlaConfigurationRepository;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import com.smartlb.smartlb_ai.service.alert.AlertingService;
import com.smartlb.smartlb_ai.service.availability.AvailabilityCalculationService;
import com.smartlb.smartlb_ai.service.availability.AvailabilityCalculationService.AvailabilityCalculationResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("SloEngineService Unit Tests")
class SloEngineServiceTest {

    @Mock private SlaConfigurationRepository slaConfigurationRepository;
    @Mock private TelemetryAggregateRepository telemetryAggregateRepository;
    @Mock private AvailabilityCalculationService availabilityCalculationService;
    @Mock private AlertingService alertingService;

    @InjectMocks
    private SloEngineService sloEngineService;

    private SlaConfiguration sampleSla;

    @BeforeEach
    void setUp() {
        sampleSla = SlaConfiguration.builder()
            .id(1L)
            .tenantId(10L)
            .websiteId(100L)
            .name("Production Gateway SLO")
            .targetAvailabilityPct(99.9)
            .maxP95LatencyMs(200L)
            .measurementWindowHours(24)
            .enabled(true)
            .build();
    }

    @Test
    @DisplayName("Calculates healthy availability SLO and remaining error budget")
    void calculateAvailabilitySlo_Healthy() {
        Instant now = Instant.now();
        Instant start = now.minusSeconds(86400);

        when(availabilityCalculationService.calculateAvailability(eq(10L), eq(100L), any(), any(), eq(ServiceType.WEBSITE)))
            .thenReturn(new AvailabilityCalculationResult(86400L, 43L, 86357L, 99.95, 1, 1000L, 2L, 100.0));

        TelemetryAggregate agg = TelemetryAggregate.builder()
            .totalRequests(10000L)
            .successfulRequests(9995L)
            .error5xxCount(5L)
            .build();

        when(telemetryAggregateRepository.findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(eq(10L), eq(100L), any(), any()))
            .thenReturn(List.of(agg));

        SloStatusResponse response = sloEngineService.calculateAvailabilitySlo(sampleSla, start, now);

        assertThat(response.compliant()).isTrue();
        assertThat(response.currentValue()).isEqualTo(99.95);
        assertThat(response.remainingErrorBudgetPct()).isGreaterThan(0.0);
        assertThat(response.status()).isEqualTo("HEALTHY");
    }

    @Test
    @DisplayName("Detects breached availability SLO and depleted error budget")
    void calculateAvailabilitySlo_Breached() {
        Instant now = Instant.now();
        Instant start = now.minusSeconds(86400);

        when(availabilityCalculationService.calculateAvailability(eq(10L), eq(100L), any(), any(), eq(ServiceType.WEBSITE)))
            .thenReturn(new AvailabilityCalculationResult(86400L, 1296L, 85104L, 98.50, 5, 1000L, 50L, 100.0));

        TelemetryAggregate agg = TelemetryAggregate.builder()
            .totalRequests(10000L)
            .successfulRequests(9850L)
            .error5xxCount(150L)
            .build();

        when(telemetryAggregateRepository.findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(eq(10L), eq(100L), any(), any()))
            .thenReturn(List.of(agg));

        SloStatusResponse response = sloEngineService.calculateAvailabilitySlo(sampleSla, start, now);

        assertThat(response.compliant()).isFalse();
        assertThat(response.remainingErrorBudgetPct()).isEqualTo(0.0);
        assertThat(response.status()).isEqualTo("BREACHED");
    }
}
