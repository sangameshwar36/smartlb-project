package com.smartlb.smartlb_ai.service.state;

import com.smartlb.smartlb_ai.enums.CircuitBreakerState;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import lombok.Getter;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Concurrency-safe, in-memory runtime operational state for a registered backend server.
 * Tracks active in-flight HTTP requests, health probes, and circuit-breaker states without database write overhead.
 */
@Getter
public class BackendRuntimeState {

    private final Long serverId;
    private final AtomicInteger activeRequests = new AtomicInteger(0);
    private final AtomicInteger activeWebSocketConnections = new AtomicInteger(0);
    private final AtomicInteger activeSseStreams = new AtomicInteger(0);
    private final AtomicInteger activeGrpcStreams = new AtomicInteger(0);
    private final AtomicInteger consecutiveFailures = new AtomicInteger(0);
    private final AtomicInteger consecutiveSuccesses = new AtomicInteger(0);

    private volatile HealthStatus healthStatus;
    private volatile long lastResponseTimeMs = -1;
    private volatile Instant lastProbeTime;
    private volatile boolean deleted = false;

    // Circuit Breaker State
    private volatile CircuitBreakerState circuitBreakerState = CircuitBreakerState.CLOSED;
    private volatile Instant circuitBreakerOpenUntil;
    private final AtomicInteger halfOpenProbeCount = new AtomicInteger(0);
    private final AtomicInteger consecutiveProxyFailures = new AtomicInteger(0);
    private final AtomicInteger consecutiveProxySuccesses = new AtomicInteger(0);

    public BackendRuntimeState(Long serverId, HealthStatus initialStatus) {
        this.serverId = serverId;
        this.healthStatus = initialStatus != null ? initialStatus : HealthStatus.UNKNOWN;
    }

    public int incrementActiveRequests() {
        return activeRequests.incrementAndGet();
    }

    public int decrementActiveRequests() {
        return activeRequests.updateAndGet(val -> val > 0 ? val - 1 : 0);
    }

    public int getActiveRequestsCount() {
        return Math.max(0, activeRequests.get() + getActiveStreamingConnections());
    }

    public int getHttpRequestsCount() {
        return Math.max(0, activeRequests.get());
    }

    public int incrementStreamingConnections(String protocol) {
        if ("WEBSOCKET".equalsIgnoreCase(protocol)) return activeWebSocketConnections.incrementAndGet();
        if ("SSE".equalsIgnoreCase(protocol)) return activeSseStreams.incrementAndGet();
        if ("GRPC".equalsIgnoreCase(protocol) || "GRPC_HTTP2".equalsIgnoreCase(protocol)) return activeGrpcStreams.incrementAndGet();
        return 0;
    }

    public int decrementStreamingConnections(String protocol) {
        if ("WEBSOCKET".equalsIgnoreCase(protocol)) return activeWebSocketConnections.updateAndGet(val -> val > 0 ? val - 1 : 0);
        if ("SSE".equalsIgnoreCase(protocol)) return activeSseStreams.updateAndGet(val -> val > 0 ? val - 1 : 0);
        if ("GRPC".equalsIgnoreCase(protocol) || "GRPC_HTTP2".equalsIgnoreCase(protocol)) return activeGrpcStreams.updateAndGet(val -> val > 0 ? val - 1 : 0);
        return 0;
    }

    public int getActiveStreamingConnections() {
        return activeWebSocketConnections.get() + activeSseStreams.get() + activeGrpcStreams.get();
    }

    public int getActiveWebSocketConnections() {
        return activeWebSocketConnections.get();
    }

    public int getActiveSseStreams() {
        return activeSseStreams.get();
    }

    public int getActiveGrpcStreams() {
        return activeGrpcStreams.get();
    }

    public void markDeleted() {
        this.deleted = true;
    }

    public boolean isDeleted() {
        return this.deleted;
    }

    /**
     * Record a successful health probe outcome.
     */
    public boolean recordSuccess(long responseTimeMs, int recoveryThreshold) {
        this.lastResponseTimeMs = responseTimeMs;
        this.lastProbeTime = Instant.now();
        this.consecutiveFailures.set(0);
        int successes = this.consecutiveSuccesses.incrementAndGet();

        if (this.healthStatus != HealthStatus.HEALTHY && successes >= recoveryThreshold) {
            this.healthStatus = HealthStatus.HEALTHY;
            return true;
        }
        return false;
    }

    /**
     * Record a failed health probe outcome.
     */
    public boolean recordFailure(int failureThreshold) {
        this.lastProbeTime = Instant.now();
        this.consecutiveSuccesses.set(0);
        int failures = this.consecutiveFailures.incrementAndGet();

        if (this.healthStatus != HealthStatus.UNHEALTHY && failures >= failureThreshold) {
            this.healthStatus = HealthStatus.UNHEALTHY;
            return true;
        }
        return false;
    }

    public void setHealthStatusDirectly(HealthStatus status) {
        this.healthStatus = status;
    }

    // --- Circuit Breaker Lifecycle Methods ---

    public CircuitBreakerState getCircuitBreakerState() {
        if (circuitBreakerState == CircuitBreakerState.OPEN) {
            if (circuitBreakerOpenUntil != null && Instant.now().isAfter(circuitBreakerOpenUntil)) {
                // Transition OPEN -> HALF_OPEN automatically after expiry
                circuitBreakerState = CircuitBreakerState.HALF_OPEN;
                halfOpenProbeCount.set(0);
            }
        }
        return circuitBreakerState;
    }

    public boolean isCircuitBreakerEligible(int halfOpenProbeLimit) {
        CircuitBreakerState current = getCircuitBreakerState();
        if (current == CircuitBreakerState.CLOSED) {
            return true;
        }
        if (current == CircuitBreakerState.HALF_OPEN) {
            return halfOpenProbeCount.incrementAndGet() <= halfOpenProbeLimit;
        }
        return false; // OPEN is excluded from normal routing
    }

    public void tripCircuitBreaker(int openDurationSeconds) {
        this.circuitBreakerState = CircuitBreakerState.OPEN;
        this.circuitBreakerOpenUntil = Instant.now().plusSeconds(openDurationSeconds);
        this.consecutiveProxyFailures.set(0);
        this.consecutiveProxySuccesses.set(0);
        this.halfOpenProbeCount.set(0);
    }

    public void resetCircuitBreaker() {
        this.circuitBreakerState = CircuitBreakerState.CLOSED;
        this.circuitBreakerOpenUntil = null;
        this.consecutiveProxyFailures.set(0);
        this.consecutiveProxySuccesses.set(0);
        this.halfOpenProbeCount.set(0);
    }

    public boolean recordProxySuccess() {
        consecutiveProxyFailures.set(0);
        if (circuitBreakerState == CircuitBreakerState.HALF_OPEN) {
            int successes = consecutiveProxySuccesses.incrementAndGet();
            if (successes >= 2) {
                resetCircuitBreaker();
                return true;
            }
        }
        return false;
    }

    public boolean recordProxyFailure(int failureThreshold, int openDurationSeconds) {
        consecutiveProxySuccesses.set(0);
        if (circuitBreakerState == CircuitBreakerState.HALF_OPEN) {
            tripCircuitBreaker(openDurationSeconds);
            return true;
        }
        int failures = consecutiveProxyFailures.incrementAndGet();
        if (circuitBreakerState == CircuitBreakerState.CLOSED && failures >= failureThreshold) {
            tripCircuitBreaker(openDurationSeconds);
            return true;
        }
        return false;
    }
}
