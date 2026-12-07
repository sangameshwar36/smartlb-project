package com.smartlb.smartlb_ai.service.observability;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Thread-safe bounded trace repository storing recent distributed traces for real-time waterfall inspection.
 */
@Service
@Slf4j
public class TraceRepositoryService {

    private static final int MAX_TRACES_CAPACITY = 2000;

    private final ConcurrentLinkedDeque<TraceRecord> traceQueue = new ConcurrentLinkedDeque<>();
    private final ConcurrentHashMap<String, TraceRecord> traceIndex = new ConcurrentHashMap<>();

    /**
     * Records a completed trace record in the bounded store.
     */
    public void recordTrace(TraceRecord record) {
        if (record == null || record.traceId() == null) {
            return;
        }

        traceIndex.put(record.traceId(), record);
        traceQueue.addFirst(record);

        // Evict oldest if exceeding capacity
        while (traceQueue.size() > MAX_TRACES_CAPACITY) {
            TraceRecord oldest = traceQueue.pollLast();
            if (oldest != null) {
                traceIndex.remove(oldest.traceId());
            }
        }
    }

    /**
     * Finds a trace by its 128-bit hex trace ID.
     */
    public Optional<TraceRecord> findByTraceId(String traceId) {
        if (traceId == null || traceId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(traceIndex.get(traceId.toLowerCase().trim()));
    }

    /**
     * Queries recent traces matching tenant, website, error filter, and pagination.
     */
    public List<TraceRecord> queryTraces(Long tenantId, Long websiteId, Boolean errorsOnly, int limit) {
        int max = Math.min(Math.max(limit, 1), 200);

        return traceQueue.stream()
            .filter(t -> tenantId == null || Objects.equals(t.tenantId(), tenantId))
            .filter(t -> websiteId == null || Objects.equals(t.websiteId(), websiteId))
            .filter(t -> errorsOnly == null || !errorsOnly || !t.success())
            .limit(max)
            .toList();
    }

    /**
     * Returns total stored traces count.
     */
    public int size() {
        return traceIndex.size();
    }
}

