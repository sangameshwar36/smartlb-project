package com.smartlb.smartlb_ai.service.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Service that records operational load balancer and proxy metrics into Micrometer
 * with bounded label cardinality to safeguard Prometheus time-series limits.
 */
@Service
@Slf4j
public class LoadBalancerMetricsService {

    private final MeterRegistry meterRegistry;

    private final AtomicInteger activeRequestsGauge = new AtomicInteger(0);
    private final AtomicInteger healthyBackendsGauge = new AtomicInteger(0);
    private final AtomicInteger unhealthyBackendsGauge = new AtomicInteger(0);

    // Streaming protocol gauges & counters (Phase 7.3)
    private final AtomicInteger activeWebSocketsGauge = new AtomicInteger(0);
    private final AtomicInteger activeSseGauge = new AtomicInteger(0);
    private final AtomicInteger activeGrpcGauge = new AtomicInteger(0);
    private final java.util.concurrent.atomic.AtomicLong totalBytesUpstream = new java.util.concurrent.atomic.AtomicLong(0);
    private final java.util.concurrent.atomic.AtomicLong totalBytesDownstream = new java.util.concurrent.atomic.AtomicLong(0);
    private final java.util.concurrent.atomic.AtomicLong protocolUpgradeRejections = new java.util.concurrent.atomic.AtomicLong(0);

    // Cache metrics to avoid re-registration overhead
    private final ConcurrentHashMap<String, Counter> requestCounters = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Counter> routingCounters = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Counter> failureCounters = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Timer> requestTimers = new ConcurrentHashMap<>();

    @Autowired
    public LoadBalancerMetricsService(@Autowired(required = false) MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        if (meterRegistry != null) {
            meterRegistry.gauge("smartlb.proxy.active.requests", activeRequestsGauge);
            meterRegistry.gauge("smartlb.backends.healthy", healthyBackendsGauge);
            meterRegistry.gauge("smartlb.backends.unhealthy", unhealthyBackendsGauge);
            meterRegistry.gauge("smartlb.streaming.active.websockets", activeWebSocketsGauge);
            meterRegistry.gauge("smartlb.streaming.active.sse", activeSseGauge);
            meterRegistry.gauge("smartlb.streaming.active.grpc", activeGrpcGauge);
        }
    }

    /**
     * Records an incoming proxied request with bounded tags.
     */
    public void recordRequest(String method, String domain, int statusCode, long durationMs) {
        if (meterRegistry == null) return;

        String statusClass = getStatusClass(statusCode);
        String safeMethod = (method != null && !method.isBlank()) ? method.toUpperCase() : "UNKNOWN";
        String safeDomain = (domain != null && !domain.isBlank()) ? domain.toLowerCase() : "default";

        // 1. Counter: smartlb.requests.total
        String counterKey = safeMethod + ":" + safeDomain + ":" + statusClass;
        requestCounters.computeIfAbsent(counterKey, k ->
            Counter.builder("smartlb.requests.total")
                .description("Total HTTP requests routed through SmartLB-AI")
                .tag("method", safeMethod)
                .tag("domain", safeDomain)
                .tag("status_class", statusClass)
                .register(meterRegistry)
        ).increment();

        // 2. Timer: smartlb.request.duration.seconds
        String timerKey = safeDomain + ":" + statusClass;
        requestTimers.computeIfAbsent(timerKey, k ->
            Timer.builder("smartlb.request.duration.seconds")
                .description("Execution latency of routed proxy requests")
                .tag("domain", safeDomain)
                .tag("status_class", statusClass)
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(meterRegistry)
        ).record(Duration.ofMillis(Math.max(0, durationMs)));
    }

    /**
     * Records a routing algorithm selection.
     */
    public void recordRoutingDecision(String strategy) {
        if (meterRegistry == null) return;
        String safeStrategy = strategy != null ? strategy.toUpperCase() : "ROUND_ROBIN";
        routingCounters.computeIfAbsent(safeStrategy, s ->
            Counter.builder("smartlb.routing.decisions.total")
                .description("Total routing decisions categorized by strategy algorithm")
                .tag("strategy", safeStrategy)
                .register(meterRegistry)
        ).increment();
    }

    /**
     * Records an upstream backend connection failure or timeout.
     */
    public void recordBackendFailure(String reason) {
        if (meterRegistry == null) return;
        String safeReason = reason != null ? reason.toLowerCase() : "unknown";
        failureCounters.computeIfAbsent(safeReason, r ->
            Counter.builder("smartlb.backend.failures.total")
                .description("Total upstream backend failures categorized by cause")
                .tag("reason", safeReason)
                .register(meterRegistry)
        ).increment();
    }

    public void recordStreamingConnectionOpened(String protocol) {
        if ("WEBSOCKET".equalsIgnoreCase(protocol)) activeWebSocketsGauge.incrementAndGet();
        else if ("SSE".equalsIgnoreCase(protocol)) activeSseGauge.incrementAndGet();
        else if ("GRPC".equalsIgnoreCase(protocol) || "GRPC_HTTP2".equalsIgnoreCase(protocol)) activeGrpcGauge.incrementAndGet();
    }

    public void recordStreamingConnectionClosed(String protocol, long bytesUp, long bytesDown) {
        if ("WEBSOCKET".equalsIgnoreCase(protocol)) activeWebSocketsGauge.updateAndGet(v -> Math.max(0, v - 1));
        else if ("SSE".equalsIgnoreCase(protocol)) activeSseGauge.updateAndGet(v -> Math.max(0, v - 1));
        else if ("GRPC".equalsIgnoreCase(protocol) || "GRPC_HTTP2".equalsIgnoreCase(protocol)) activeGrpcGauge.updateAndGet(v -> Math.max(0, v - 1));

        totalBytesUpstream.addAndGet(Math.max(0, bytesUp));
        totalBytesDownstream.addAndGet(Math.max(0, bytesDown));
    }

    public void recordUpgradeRejected(String protocol) {
        protocolUpgradeRejections.incrementAndGet();
    }

    public int getActiveWebSockets() {
        return activeWebSocketsGauge.get();
    }

    public int getActiveSse() {
        return activeSseGauge.get();
    }

    public int getActiveGrpc() {
        return activeGrpcGauge.get();
    }

    public long getTotalBytesUpstream() {
        return totalBytesUpstream.get();
    }

    public long getTotalBytesDownstream() {
        return totalBytesDownstream.get();
    }

    public long getProtocolUpgradeRejections() {
        return protocolUpgradeRejections.get();
    }

    public void setActiveRequests(int count) {
        activeRequestsGauge.set(Math.max(0, count));
    }

    public void updateBackendCounts(int healthy, int unhealthy) {
        healthyBackendsGauge.set(Math.max(0, healthy));
        unhealthyBackendsGauge.set(Math.max(0, unhealthy));
    }

    private String getStatusClass(int statusCode) {
        if (statusCode >= 200 && statusCode < 300) return "2xx";
        if (statusCode >= 300 && statusCode < 400) return "3xx";
        if (statusCode >= 400 && statusCode < 500) return "4xx";
        if (statusCode >= 500) return "5xx";
        return "other";
    }
}

