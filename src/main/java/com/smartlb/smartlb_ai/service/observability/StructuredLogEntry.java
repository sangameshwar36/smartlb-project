package com.smartlb.smartlb_ai.service.observability;

import lombok.Builder;

import java.time.Instant;
import java.util.Map;

/**
 * Structured, JSON-serializable log record with trace correlation and contextual identifiers.
 */
@Builder
public record StructuredLogEntry(
    String id,
    Instant timestamp,
    String level,
    String serviceName,
    String environment,
    Long tenantId,
    Long websiteId,
    String traceId,
    String spanId,
    String operationName,
    String eventType,
    String message,
    String errorCategory,
    Map<String, String> metadata
) {}

