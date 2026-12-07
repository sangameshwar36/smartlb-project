package com.smartlb.smartlb_ai.service.telemetry;

import lombok.Getter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe accumulator holding raw request telemetry within the current active aggregation window.
 */
@Getter
public class WindowMetricsAccumulator {

    private final Long tenantId;
    private final Long websiteId;
    private final Long backendId;

    private final AtomicLong totalRequests = new AtomicLong(0);
    private final AtomicLong successfulRequests = new AtomicLong(0);
    private final AtomicLong error4xxCount = new AtomicLong(0);
    private final AtomicLong error5xxCount = new AtomicLong(0);
    private final AtomicLong timeoutCount = new AtomicLong(0);
    private final AtomicLong connectionFailureCount = new AtomicLong(0);
    private final AtomicLong latencySumMs = new AtomicLong(0);

    // Bounded concurrent queue for latency percentile calculations
    private final ConcurrentLinkedQueue<Long> latencies = new ConcurrentLinkedQueue<>();
    private static final int MAX_LATENCY_SAMPLES = 5000;

    public WindowMetricsAccumulator(Long tenantId, Long websiteId, Long backendId) {
        this.tenantId = tenantId;
        this.websiteId = websiteId;
        this.backendId = backendId;
    }

    public void record(RequestTelemetryEvent event) {
        totalRequests.incrementAndGet();
        latencySumMs.addAndGet(event.getLatencyMs());

        if (event.isSuccess()) {
            successfulRequests.incrementAndGet();
        }

        int status = event.getStatusCode();
        if (status >= 400 && status < 500) {
            error4xxCount.incrementAndGet();
        } else if (status >= 500) {
            error5xxCount.incrementAndGet();
        }

        if (event.isTimeout()) {
            timeoutCount.incrementAndGet();
        }
        if (event.isConnectionFailure()) {
            connectionFailureCount.incrementAndGet();
        }

        if (latencies.size() < MAX_LATENCY_SAMPLES) {
            latencies.add(event.getLatencyMs());
        }
    }

    public List<Long> getSortedLatencies() {
        List<Long> list = new ArrayList<>(latencies);
        Collections.sort(list);
        return list;
    }

    public static double calculatePercentile(List<Long> sorted, double percentile) {
        if (sorted == null || sorted.isEmpty()) {
            return 0.0;
        }
        if (sorted.size() == 1) {
            return sorted.get(0);
        }
        int index = (int) Math.ceil((percentile / 100.0) * sorted.size()) - 1;
        index = Math.max(0, Math.min(index, sorted.size() - 1));
        return sorted.get(index);
    }
}
