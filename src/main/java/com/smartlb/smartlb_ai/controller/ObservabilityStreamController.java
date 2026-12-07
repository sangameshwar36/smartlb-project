package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.observability.stream.TraceReplayRequest;
import com.smartlb.smartlb_ai.dto.observability.stream.TraceReplayResult;
import com.smartlb.smartlb_ai.dto.observability.stream.TraceWaterfallDto;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.observability.RealTimeLogStreamService;
import com.smartlb.smartlb_ai.service.observability.TraceReplayService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Controller for Real-Time SSE Log Streaming, W3C Trace Waterfalls,
 * and Deterministic What-If Trace Replay.
 */
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/observability")
@RequiredArgsConstructor
@Slf4j
public class ObservabilityStreamController {

    private final RealTimeLogStreamService logStreamService;
    private final TraceReplayService traceReplayService;
    private final TenantAccessValidator tenantAccessValidator;

    /**
     * Real-time Server-Sent Events (SSE) Live Log Tail.
     * Replays the last N matching historical logs before streaming live events with zero-trust PII redaction.
     */
    @GetMapping(value = "/logs/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamLogs(
        @PathVariable Long tenantId,
        @RequestParam(required = false) String level,
        @RequestParam(required = false) String service,
        @RequestParam(required = false) String traceId,
        @RequestParam(required = false, defaultValue = "50") int replayLastN
    ) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        log.info("Client subscribed to SSE log stream for tenant: {}, level: {}, traceId: {}", tenantId, level, traceId);
        return logStreamService.subscribe(tenantId, level, service, traceId, replayLastN);
    }

    /**
     * Reconstructs the end-to-end request latency timeline across all 6 proxy hops.
     */
    @GetMapping("/traces/{traceId}/waterfall")
    public ResponseEntity<TraceWaterfallDto> getTraceWaterfall(
        @PathVariable Long tenantId,
        @PathVariable String traceId
    ) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        log.info("Generating trace waterfall for tenant: {}, traceId: {}", tenantId, traceId);
        return ResponseEntity.ok(traceReplayService.buildWaterfall(traceId, tenantId));
    }

    /**
     * Simulates how a captured historical trace request behaves under current or proposed rules.
     */
    @PostMapping("/traces/{traceId}/replay")
    public ResponseEntity<TraceReplayResult> replayTrace(
        @PathVariable Long tenantId,
        @PathVariable String traceId,
        @RequestBody(required = false) TraceReplayRequest request
    ) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        log.info("Executing what-if trace replay for tenant: {}, traceId: {}", tenantId, traceId);
        return ResponseEntity.ok(traceReplayService.replayTrace(traceId, tenantId, request));
    }
}
