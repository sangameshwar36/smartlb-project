package com.smartlb.smartlb_ai.service.observability;

import lombok.Builder;

import java.util.Map;

/**
 * A discrete timed segment of execution within a distributed trace.
 */
@Builder
public record TraceSpan(
    String spanId,
    String parentSpanId,
    String operationName,
    long startTimeNanos,
    long durationMs,
    String status,
    Map<String, String> tags,
    String errorMessage
) {}

