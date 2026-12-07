package com.smartlb.smartlb_ai.service.observability;

import com.smartlb.smartlb_ai.dto.observability.stream.OtelExportBatchDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Phase 9 — OtelTelemetryBridgeService Unit Tests")
class OtelTelemetryBridgeServiceTest {

    private OtelTelemetryBridgeService otelBridgeService;

    @BeforeEach
    void setUp() {
        otelBridgeService = new OtelTelemetryBridgeService();
    }

    @Test
    @DisplayName("Tail-based sampling: 100% force sample on HTTP 5xx errors")
    void testTailSamplingOnServerError5xx() {
        TraceRecord errorRecord = TraceRecord.builder()
            .traceId("trace-err-502")
            .tenantId(1L)
            .domain("api.smartlb.ai")
            .timestamp(Instant.now())
            .totalDurationMs(45)
            .statusCode(502)
            .success(false)
            .spans(Collections.emptyList())
            .build();

        OtelTelemetryBridgeService.SamplingDecision decision = otelBridgeService.evaluateSampling(errorRecord);

        assertThat(decision.isSampled()).isTrue();
        assertThat(decision.reason()).isEqualTo("TAIL_ERROR_5XX");

        boolean submitted = otelBridgeService.submitTrace(errorRecord);
        assertThat(submitted).isTrue();
        assertThat(otelBridgeService.getTailSampledCount().get()).isEqualTo(1);
    }

    @Test
    @DisplayName("Tail-based sampling: 100% force sample on latency spikes > 500ms")
    void testTailSamplingOnLatencySpikes() {
        TraceRecord slowRecord = TraceRecord.builder()
            .traceId("trace-slow-850")
            .tenantId(1L)
            .domain("api.smartlb.ai")
            .timestamp(Instant.now())
            .totalDurationMs(850)
            .statusCode(200)
            .success(true)
            .spans(Collections.emptyList())
            .build();

        OtelTelemetryBridgeService.SamplingDecision decision = otelBridgeService.evaluateSampling(slowRecord);

        assertThat(decision.isSampled()).isTrue();
        assertThat(decision.reason()).isEqualTo("TAIL_LATENCY_SPIKE");

        boolean submitted = otelBridgeService.submitTrace(slowRecord);
        assertThat(submitted).isTrue();
        assertThat(otelBridgeService.getTailSampledCount().get()).isEqualTo(1);
    }

    @Test
    @DisplayName("FlushBatchNow formats OTLP export batch DTO")
    void testFlushBatchNow() {
        TraceRecord record = TraceRecord.builder()
            .traceId("trace-otlp-test")
            .tenantId(1L)
            .domain("api.smartlb.ai")
            .rootOperation("GET /checkout")
            .timestamp(Instant.now())
            .totalDurationMs(120)
            .statusCode(500)
            .success(false)
            .spans(List.of(
                TraceSpan.builder()
                    .spanId("span-100")
                    .parentSpanId(null)
                    .operationName("HTTP GET /checkout")
                    .durationMs(120)
                    .status("ERROR")
                    .build()
            ))
            .build();

        otelBridgeService.submitTrace(record);
        Optional<OtelExportBatchDto> batchOpt = otelBridgeService.flushBatchNow();

        assertThat(batchOpt).isPresent();
        OtelExportBatchDto batch = batchOpt.get();
        assertThat(batch.getResourceServiceName()).isEqualTo("smartlb-backend");
        assertThat(batch.isTailSampled()).isTrue();
        assertThat(batch.getSpanCount()).isGreaterThan(0);
        assertThat(otelBridgeService.getExportedBatchCount().get()).isEqualTo(1);
    }
}
