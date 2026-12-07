package com.smartlb.smartlb_ai.service.telemetry;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Telemetry Collector Service Unit Tests")
class TelemetryCollectorServiceTest {

    @Mock
    private TelemetryAggregateRepository telemetryAggregateRepository;

    private SmartLbProperties properties;
    private TelemetryCollectorService collectorService;

    @BeforeEach
    void setUp() {
        properties = new SmartLbProperties();
        properties.getTelemetry().setEnabled(true);
        collectorService = new TelemetryCollectorService(properties, telemetryAggregateRepository);
    }

    @Test
    @DisplayName("Flushes in-memory accumulators and persists windowed aggregates")
    void testFlushAggregates() {
        // Record 3 events
        collectorService.recordRequest(RequestTelemetryEvent.builder()
            .tenantId(1L).websiteId(10L).backendId(100L)
            .httpMethod("GET").statusCode(200).latencyMs(50)
            .success(true).timeout(false).connectionFailure(false)
            .timestamp(Instant.now()).build());

        collectorService.recordRequest(RequestTelemetryEvent.builder()
            .tenantId(1L).websiteId(10L).backendId(100L)
            .httpMethod("GET").statusCode(500).latencyMs(150)
            .success(false).timeout(false).connectionFailure(false)
            .timestamp(Instant.now()).build());

        collectorService.flushAggregates();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TelemetryAggregate>> captor = ArgumentCaptor.forClass(List.class);
        verify(telemetryAggregateRepository).saveAll(captor.capture());

        List<TelemetryAggregate> saved = captor.getValue();
        assertThat(saved).hasSize(1);
        TelemetryAggregate agg = saved.get(0);
        assertThat(agg.getTotalRequests()).isEqualTo(2);
        assertThat(agg.getSuccessfulRequests()).isEqualTo(1);
        assertThat(agg.getError5xxCount()).isEqualTo(1);
        assertThat(agg.getAvgLatencyMs()).isEqualTo(100.0);
    }

    @Test
    @DisplayName("Disabled telemetry does not record or persist aggregates")
    void testDisabledTelemetry() {
        properties.getTelemetry().setEnabled(false);
        collectorService.recordRequest(RequestTelemetryEvent.builder()
            .tenantId(1L).websiteId(10L).backendId(100L)
            .httpMethod("GET").statusCode(200).latencyMs(50)
            .success(true).timeout(false).connectionFailure(false)
            .timestamp(Instant.now()).build());

        collectorService.flushAggregates();
        verifyNoInteractions(telemetryAggregateRepository);
    }
}
