package com.smartlb.smartlb_ai.service.observability;

import lombok.Builder;

import java.time.Instant;
import java.util.List;

/**
 * Complete lifecycle representation of an end-to-end request passing through SmartLB-AI.
 */
@Builder
public record TraceRecord(
    String traceId,
    Long tenantId,
    Long websiteId,
    String domain,
    String rootOperation,
    Instant timestamp,
    long totalDurationMs,
    int statusCode,
    boolean success,
    List<TraceSpan> spans
) {}

