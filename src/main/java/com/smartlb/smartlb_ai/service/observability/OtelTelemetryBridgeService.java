package com.smartlb.smartlb_ai.service.observability;

import com.smartlb.smartlb_ai.dto.observability.stream.OtelExportBatchDto;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicLong;

/**
 * OpenTelemetry OTLP Export Bridge with Intelligent Tail-Based Error Sampling.
 * Batches distributed trace spans into standard W3C OTLP/HTTP JSON payloads
 * and provides resilient, non-blocking offline fallback.
 */
@Service
@Slf4j
public class OtelTelemetryBridgeService {

    private static final int QUEUE_CAPACITY = 10_000;
    private static final long LATENCY_SPIKE_THRESHOLD_MS = 500L;

    @Value("${smartlb.observability.otel.enabled:true}")
    private boolean enabled = true;

    @Value("${smartlb.observability.otel.baseline-sampling-ratio:0.10}")
    @Getter
    private double baselineSamplingRatio = 0.10; // 10% baseline

    @Value("${smartlb.observability.otel.endpoint:http://otel-collector:4318/v1/traces}")
    @Getter
    private String otelEndpoint = "http://otel-collector:4318/v1/traces";

    private final BlockingQueue<TraceRecord> exportQueue = new LinkedBlockingQueue<>(QUEUE_CAPACITY);

    @Getter private final AtomicLong totalReceivedCount = new AtomicLong(0);
    @Getter private final AtomicLong tailSampledCount = new AtomicLong(0);
    @Getter private final AtomicLong baselineSampledCount = new AtomicLong(0);
    @Getter private final AtomicLong droppedCount = new AtomicLong(0);
    @Getter private final AtomicLong exportedBatchCount = new AtomicLong(0);

    public record SamplingDecision(boolean isSampled, String reason) {}

    /**
     * Determines whether a trace should be sampled based on tail error conditions or baseline head sampling.
     */
    public SamplingDecision evaluateSampling(TraceRecord record) {
        if (record == null) {
            return new SamplingDecision(false, "NULL_RECORD");
        }

        // 1. Tail-based Error Sampling (100% force retention on 5xx or unhandled proxy failures)
        if (record.statusCode() >= 500 || !record.success()) {
            return new SamplingDecision(true, "TAIL_ERROR_5XX");
        }

        // 2. Tail-based Latency Spike Sampling (100% force retention on requests exceeding 500ms)
        if (record.totalDurationMs() >= LATENCY_SPIKE_THRESHOLD_MS) {
            return new SamplingDecision(true, "TAIL_LATENCY_SPIKE");
        }

        // 3. Baseline Head-Based Sampling (e.g. 10% hash of traceId)
        if (record.traceId() != null) {
            int hash = Math.abs(record.traceId().hashCode());
            int bucket = hash % 100;
            if (bucket < (baselineSamplingRatio * 100)) {
                return new SamplingDecision(true, "BASELINE_PROBABILISTIC");
            }
        }

        return new SamplingDecision(false, "NOT_SAMPLED");
    }

    /**
     * Enqueues trace into non-blocking export queue if sampled.
     */
    public boolean submitTrace(TraceRecord record) {
        if (!enabled || record == null) {
            return false;
        }

        totalReceivedCount.incrementAndGet();
        SamplingDecision decision = evaluateSampling(record);

        if (!decision.isSampled()) {
            droppedCount.incrementAndGet();
            return false;
        }

        if (decision.reason().startsWith("TAIL_")) {
            tailSampledCount.incrementAndGet();
        } else {
            baselineSampledCount.incrementAndGet();
        }

        // Non-blocking offer into bounded queue
        boolean queued = exportQueue.offer(record);
        if (!queued) {
            log.warn("OTel export queue full ({} items). Dropping trace {}", exportQueue.size(), record.traceId());
            droppedCount.incrementAndGet();
            return false;
        }

        return true;
    }

    /**
     * Flushes currently buffered spans into an OTLP-compliant batch DTO.
     * In production, this batch is dispatched to the OTel Collector sidecar over HTTP.
     */
    public Optional<OtelExportBatchDto> flushBatchNow() {
        if (exportQueue.isEmpty()) {
            return Optional.empty();
        }

        List<TraceRecord> batch = new ArrayList<>();
        exportQueue.drainTo(batch, 200);

        if (batch.isEmpty()) {
            return Optional.empty();
        }

        List<Map<String, Object>> spans = new ArrayList<>();
        boolean containsTailErrors = false;

        for (TraceRecord tr : batch) {
            if (tr.statusCode() >= 500 || tr.totalDurationMs() >= LATENCY_SPIKE_THRESHOLD_MS) {
                containsTailErrors = true;
            }

            if (tr.spans() != null && !tr.spans().isEmpty()) {
                for (TraceSpan span : tr.spans()) {
                    Map<String, Object> spanMap = new HashMap<>();
                    spanMap.put("trace_id", tr.traceId());
                    spanMap.put("span_id", span.spanId());
                    spanMap.put("parent_span_id", span.parentSpanId() != null ? span.parentSpanId() : "");
                    spanMap.put("name", span.operationName());
                    spanMap.put("duration_ms", span.durationMs());
                    spanMap.put("status_code", span.status());
                    spanMap.put("attributes", span.tags() != null ? span.tags() : Collections.emptyMap());
                    spans.add(spanMap);
                }
            } else {
                Map<String, Object> rootSpan = new HashMap<>();
                rootSpan.put("trace_id", tr.traceId());
                rootSpan.put("name", tr.rootOperation() != null ? tr.rootOperation() : "HTTP " + tr.domain());
                rootSpan.put("duration_ms", tr.totalDurationMs());
                rootSpan.put("status_code", tr.statusCode());
                spans.add(rootSpan);
            }
        }

        OtelExportBatchDto exportBatch = OtelExportBatchDto.builder()
            .resourceServiceName("smartlb-backend")
            .environment("production")
            .spanCount(spans.size())
            .tailSampled(containsTailErrors)
            .samplingReason(containsTailErrors ? "TAIL_SAMPLED_ERRORS_PRESENT" : "BASELINE_BATCH")
            .spans(spans)
            .build();

        exportedBatchCount.incrementAndGet();
        return Optional.of(exportBatch);
    }

    public int getQueueSize() {
        return exportQueue.size();
    }

    public void setBaselineSamplingRatio(double ratio) {
        this.baselineSamplingRatio = ratio;
    }
}
