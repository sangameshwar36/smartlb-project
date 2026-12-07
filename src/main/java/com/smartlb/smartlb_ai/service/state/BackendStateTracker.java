package com.smartlb.smartlb_ai.service.state;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

@Component
public class BackendStateTracker {

    private final ConcurrentHashMap<Long, BackendRuntimeState> states =
            new ConcurrentHashMap<>();

    /**
     * Returns the existing runtime state or initializes it using
     * the backend's persisted health status.
     */
    public BackendRuntimeState getOrCreate(BackendServer server) {
        if (server == null || server.getId() == null) {
            throw new IllegalArgumentException(
                    "Backend server and its ID must not be null"
            );
        }

        return states.computeIfAbsent(
                server.getId(),
                id -> new BackendRuntimeState(
                        id,
                        server.getHealthStatus() != null
                                ? server.getHealthStatus()
                                : HealthStatus.UNKNOWN
                )
        );
    }

    /**
     * Initializes state when only the backend ID and initial health
     * status are available.
     */
    public BackendRuntimeState getOrCreate(
            Long serverId,
            HealthStatus initialStatus
    ) {
        if (serverId == null) {
            throw new IllegalArgumentException(
                    "Backend server ID must not be null"
            );
        }

        return states.computeIfAbsent(
                serverId,
                id -> new BackendRuntimeState(
                        id,
                        initialStatus != null
                                ? initialStatus
                                : HealthStatus.UNKNOWN
                )
        );
    }

    /**
     * Returns the active request count.
     *
     * Callers should initialize the runtime state before routing.
     * A missing state is reported explicitly rather than silently
     * being interpreted as zero active requests.
     */
    public int getActiveRequests(Long serverId) {
        BackendRuntimeState state = requireState(serverId);
        return state.getActiveRequestsCount();
    }

    /**
     * Increments the active request count.
     */
    public void incrementActiveRequests(Long serverId) {
        BackendRuntimeState state = requireState(serverId);
        state.incrementActiveRequests();
    }

    /**
     * Decrements the active request count.
     *
     * Safely handles backends deleted while requests were in flight,
     * removing their state once in-flight requests drop to zero.
     */
    public void decrementActiveRequests(Long serverId) {
        if (serverId == null) {
            return;
        }

        BackendRuntimeState state = states.get(serverId);
        if (state == null) {
            return;
        }

        int remaining = state.decrementActiveRequests();
        if (state.isDeleted() && remaining == 0) {
            states.remove(serverId, state);
        }
    }

    /**
     * Increments active streaming connections for a specific protocol.
     */
    public void incrementStreamingConnections(Long serverId, String protocol) {
        BackendRuntimeState state = requireState(serverId);
        state.incrementStreamingConnections(protocol);
    }

    /**
     * Decrements active streaming connections for a specific protocol.
     */
    public void decrementStreamingConnections(Long serverId, String protocol) {
        if (serverId == null) return;
        BackendRuntimeState state = states.get(serverId);
        if (state == null) return;
        state.decrementStreamingConnections(protocol);
        if (state.isDeleted() && state.getActiveRequestsCount() == 0) {
            states.remove(serverId, state);
        }
    }

    /**
     * Gets total active streaming connections on a backend server.
     */
    public int getActiveStreamingConnections(Long serverId) {
        BackendRuntimeState state = states.get(serverId);
        return state != null ? state.getActiveStreamingConnections() : 0;
    }

    /**
     * Returns a summary of active streaming connections grouped by backend identifier.
     */
    public java.util.Map<String, Integer> getActiveStreamsSummary() {
        java.util.Map<String, Integer> summary = new java.util.HashMap<>();
        for (java.util.Map.Entry<Long, BackendRuntimeState> entry : states.entrySet()) {
            int streams = entry.getValue().getActiveStreamingConnections();
            if (streams > 0) {
                summary.put("backend-" + entry.getKey(), streams);
            }
        }
        return summary;
    }

    /**
     * Returns runtime health, initializing state from the persisted
     * backend status when necessary.
     */
    public HealthStatus getRuntimeHealth(BackendServer server) {
        return getOrCreate(server).getHealthStatus();
    }

    /**
     * Updates runtime health, creating state if it does not exist.
     */
    public void setHealthStatus(Long serverId, HealthStatus status) {
        BackendRuntimeState state = getOrCreate(serverId, status);
        state.setHealthStatusDirectly(
                status != null ? status : HealthStatus.UNKNOWN
        );
    }

    public com.smartlb.smartlb_ai.enums.CircuitBreakerState getCircuitBreakerState(BackendServer server) {
        return getOrCreate(server).getCircuitBreakerState();
    }

    public boolean isCircuitBreakerEligible(BackendServer server) {
        return isCircuitBreakerEligible(server, 3);
    }

    public boolean isCircuitBreakerEligible(BackendServer server, int halfOpenProbeLimit) {
        return getOrCreate(server).isCircuitBreakerEligible(halfOpenProbeLimit);
    }

    public void tripCircuitBreaker(Long serverId, int openDurationSeconds) {
        if (serverId != null && states.containsKey(serverId)) {
            states.get(serverId).tripCircuitBreaker(openDurationSeconds);
        }
    }

    public void tripCircuitBreaker(Long serverId, String reason) {
        tripCircuitBreaker(serverId, 30);
    }

    public void resetCircuitBreaker(Long serverId) {
        if (serverId != null && states.containsKey(serverId)) {
            states.get(serverId).resetCircuitBreaker();
        }
    }

    public boolean recordProxyFailure(Long serverId) {
        return recordProxyFailure(serverId, 5, 30);
    }

    public boolean recordProxySuccess(Long serverId) {
        if (serverId != null && states.containsKey(serverId)) {
            return states.get(serverId).recordProxySuccess();
        }
        return false;
    }

    public boolean recordProxyFailure(Long serverId, int failureThreshold, int openDurationSeconds) {
        if (serverId != null && states.containsKey(serverId)) {
            return states.get(serverId).recordProxyFailure(failureThreshold, openDurationSeconds);
        }
        return false;
    }

    /**
     * Safely marks a backend's runtime state for removal after deletion.
     * If there are no in-flight requests, it is removed immediately.
     * If in-flight requests remain, removal is deferred until the final
     * active request completes.
     */
    public void remove(Long serverId) {
        if (serverId == null) {
            return;
        }

        BackendRuntimeState state = states.get(serverId);
        if (state != null) {
            state.markDeleted();
            if (state.getActiveRequestsCount() == 0) {
                states.remove(serverId, state);
            }
        }
    }

    /**
     * Checks whether runtime state has been initialized.
     */
    public boolean contains(Long serverId) {
        return serverId != null && states.containsKey(serverId);
    }

    /**
     * Returns the number of currently registered runtime states.
     */
    public int size() {
        return states.size();
    }

    /**
     * Clears all registered runtime states.
     */
    public void clear() {
        states.clear();
    }

    private BackendRuntimeState requireState(Long serverId) {
        if (serverId == null) {
            throw new IllegalArgumentException(
                    "Backend server ID must not be null"
            );
        }

        BackendRuntimeState state = states.get(serverId);

        if (state == null) {
            throw new IllegalStateException(
                    "Runtime state not initialized for backend: " + serverId
            );
        }

        return state;
    }
}