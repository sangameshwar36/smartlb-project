package com.smartlb.smartlb_ai.service.observability;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Centralized structured logging service with automatic sensitive data redaction and trace correlation.
 */
@Service
@Slf4j
public class StructuredLogService {

    private static final int MAX_LOG_ENTRIES = 5000;
    private final ConcurrentLinkedDeque<StructuredLogEntry> logBuffer = new ConcurrentLinkedDeque<>();
    private final AtomicLong counter = new AtomicLong(1);

    @Value("${spring.profiles.active:prod}")
    private String activeProfile;

    /**
     * Appends a new structured log entry into the ring buffer after redacting any sensitive data.
     */
    public StructuredLogEntry log(
        String level,
        String serviceName,
        Long tenantId,
        Long websiteId,
        String traceId,
        String spanId,
        String operationName,
        String eventType,
        String message,
        String errorCategory,
        Map<String, String> metadata
    ) {
        // Redact message
        String safeMessage = LogRedactionHelper.redact(message);

        // Redact metadata values
        Map<String, String> safeMetadata = new HashMap<>();
        if (metadata != null) {
            for (Map.Entry<String, String> entry : metadata.entrySet()) {
                safeMetadata.put(entry.getKey(), LogRedactionHelper.redact(entry.getValue()));
            }
        }

        String logId = "log-" + counter.getAndIncrement();
        StructuredLogEntry entry = StructuredLogEntry.builder()
            .id(logId)
            .timestamp(Instant.now())
            .level(level != null ? level.toUpperCase() : "INFO")
            .serviceName(serviceName != null ? serviceName : "smartlb-loadbalancer")
            .environment(activeProfile)
            .tenantId(tenantId)
            .websiteId(websiteId)
            .traceId(traceId)
            .spanId(spanId)
            .operationName(operationName)
            .eventType(eventType)
            .message(safeMessage)
            .errorCategory(errorCategory)
            .metadata(safeMetadata)
            .build();

        logBuffer.addFirst(entry);

        while (logBuffer.size() > MAX_LOG_ENTRIES) {
            logBuffer.pollLast();
        }

        return entry;
    }

    /**
     * Queries structured logs with tenant isolation, level filters, traceId, and keyword search.
     */
    public List<StructuredLogEntry> queryLogs(
        Long tenantId,
        Long websiteId,
        String level,
        String traceId,
        String search,
        int limit
    ) {
        int max = Math.min(Math.max(limit, 1), 300);
        String filterLevel = (level != null && !level.isBlank() && !"ALL".equalsIgnoreCase(level))
            ? level.toUpperCase().trim() : null;
        String filterTrace = (traceId != null && !traceId.isBlank()) ? traceId.trim().toLowerCase() : null;
        String query = (search != null && !search.isBlank()) ? search.toLowerCase().trim() : null;

        return logBuffer.stream()
            .filter(entry -> tenantId == null || Objects.equals(entry.tenantId(), tenantId))
            .filter(entry -> websiteId == null || Objects.equals(entry.websiteId(), websiteId))
            .filter(entry -> filterLevel == null || filterLevel.equals(entry.level()))
            .filter(entry -> filterTrace == null || (entry.traceId() != null && entry.traceId().toLowerCase().contains(filterTrace)))
            .filter(entry -> query == null || (entry.message() != null && entry.message().toLowerCase().contains(query)))
            .limit(max)
            .toList();
    }

    /**
     * Total log records currently held.
     */
    public int size() {
        return logBuffer.size();
    }
}

