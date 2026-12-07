package com.smartlb.smartlb_ai.service.observability;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * High-throughput Server-Sent Events (SSE) Live Log Streaming Service.
 * Delivers real-time proxy and control-plane logs with ring-buffer replay,
 * severity/service/traceId filtering, and zero-trust PII/secret redaction.
 */
@Service
@Slf4j
public class RealTimeLogStreamService {

    private static final long SSE_TIMEOUT_MS = 300_000L; // 5 minutes

    public record StreamSubscription(
        String subscriptionId,
        Long tenantId,
        String severityFilter,
        String serviceFilter,
        String traceIdFilter,
        SseEmitter emitter
    ) {
        public boolean matches(StructuredLogEntry entry) {
            if (entry == null) return false;
            if (tenantId != null && entry.tenantId() != null && !Objects.equals(tenantId, entry.tenantId())) {
                return false;
            }
            if (severityFilter != null && !severityFilter.isBlank()) {
                if (!severityFilter.equalsIgnoreCase(entry.level())) {
                    return false;
                }
            }
            if (serviceFilter != null && !serviceFilter.isBlank()) {
                if (entry.serviceName() == null || !entry.serviceName().toLowerCase().contains(serviceFilter.toLowerCase())) {
                    return false;
                }
            }
            if (traceIdFilter != null && !traceIdFilter.isBlank()) {
                if (entry.traceId() == null || !entry.traceId().equalsIgnoreCase(traceIdFilter)) {
                    return false;
                }
            }
            return true;
        }
    }

    private final StructuredLogService structuredLogService;
    private final List<StreamSubscription> activeSubscriptions = new CopyOnWriteArrayList<>();

    public RealTimeLogStreamService(@Autowired(required = false) StructuredLogService structuredLogService) {
        this.structuredLogService = structuredLogService;
    }

    /**
     * Subscribes a client to the real-time SSE log tail.
     * Replays the last N matching historical logs from the ring buffer before streaming live events.
     */
    public SseEmitter subscribe(
        Long tenantId,
        String severityFilter,
        String serviceFilter,
        String traceIdFilter,
        int replayLastN
    ) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        String subId = UUID.randomUUID().toString();
        StreamSubscription sub = new StreamSubscription(subId, tenantId, severityFilter, serviceFilter, traceIdFilter, emitter);

        activeSubscriptions.add(sub);

        emitter.onCompletion(() -> activeSubscriptions.remove(sub));
        emitter.onTimeout(() -> {
            emitter.complete();
            activeSubscriptions.remove(sub);
        });
        emitter.onError(e -> activeSubscriptions.remove(sub));

        // 1. Initial connection ACK
        try {
            emitter.send(SseEmitter.event()
                .name("connected")
                .data(Map.of(
                    "subscriptionId", subId,
                    "tenantId", tenantId != null ? tenantId : "all",
                    "status", "CONNECTED"
                )));
        } catch (IOException e) {
            log.warn("Failed to send initial SSE connection event: {}", e.getMessage());
            emitter.completeWithError(e);
            activeSubscriptions.remove(sub);
            return emitter;
        }

        // 2. Ring-buffer replay of the last N matching historical logs
        if (replayLastN > 0 && structuredLogService != null) {
            int limit = Math.min(replayLastN, 100);
            List<StructuredLogEntry> history = structuredLogService.queryLogs(tenantId, null, severityFilter, traceIdFilter, null, limit);
            for (StructuredLogEntry logEntry : history) {
                if (sub.matches(logEntry)) {
                    StructuredLogEntry redacted = redactEntry(logEntry);
                    try {
                        emitter.send(SseEmitter.event().name("log").data(redacted));
                    } catch (IOException ex) {
                        log.debug("Error streaming historical log replay to {}: {}", subId, ex.getMessage());
                        activeSubscriptions.remove(sub);
                        break;
                    }
                }
            }
        }

        return emitter;
    }

    /**
     * Broadcasts a live structured log entry to all matching tenant subscribers.
     * Enforces mandatory PII/secret redaction before dispatching over the wire.
     */
    public void broadcastLog(StructuredLogEntry entry) {
        if (entry == null || activeSubscriptions.isEmpty()) {
            return;
        }

        StructuredLogEntry safeEntry = redactEntry(entry);
        List<StreamSubscription> deadSubs = new ArrayList<>();

        for (StreamSubscription sub : activeSubscriptions) {
            if (sub.matches(safeEntry)) {
                try {
                    sub.emitter().send(SseEmitter.event().name("log").data(safeEntry));
                } catch (Exception ex) {
                    deadSubs.add(sub);
                }
            }
        }

        if (!deadSubs.isEmpty()) {
            activeSubscriptions.removeAll(deadSubs);
        }
    }

    /**
     * Periodic SSE keep-alive ping to prevent proxy/ALB idle socket termination.
     */
    @Scheduled(fixedRate = 15000)
    public void sendHeartbeat() {
        if (activeSubscriptions.isEmpty()) return;

        List<StreamSubscription> deadSubs = new ArrayList<>();
        for (StreamSubscription sub : activeSubscriptions) {
            try {
                sub.emitter().send(SseEmitter.event().comment("keep-alive"));
            } catch (Exception e) {
                deadSubs.add(sub);
            }
        }
        if (!deadSubs.isEmpty()) {
            activeSubscriptions.removeAll(deadSubs);
        }
    }

    public int getActiveSubscriptionCount() {
        return activeSubscriptions.size();
    }

    private StructuredLogEntry redactEntry(StructuredLogEntry entry) {
        String safeMsg = LogRedactionHelper.redact(entry.message());
        Map<String, String> safeMeta = new HashMap<>();
        if (entry.metadata() != null) {
            for (Map.Entry<String, String> m : entry.metadata().entrySet()) {
                safeMeta.put(m.getKey(), LogRedactionHelper.redact(m.getValue()));
            }
        }
        return StructuredLogEntry.builder()
            .id(entry.id())
            .timestamp(entry.timestamp())
            .level(entry.level())
            .serviceName(entry.serviceName())
            .environment(entry.environment())
            .tenantId(entry.tenantId())
            .websiteId(entry.websiteId())
            .traceId(entry.traceId())
            .spanId(entry.spanId())
            .operationName(entry.operationName())
            .eventType(entry.eventType())
            .message(safeMsg)
            .errorCategory(entry.errorCategory())
            .metadata(safeMeta)
            .build();
    }
}
