package com.smartlb.smartlb_ai.dto;

import com.smartlb.smartlb_ai.enums.HealthStatus;

import java.time.Instant;

/**
 * Public response representing a backend server instance and its operational health.
 */
public record BackendServerResponse(
    Long id,
    Long websiteId,
    String name,
    String host,
    int port,
    int weight,
    boolean enabled,
    HealthStatus healthStatus,
    Instant lastHealthCheckAt,
    Instant createdAt,
    Instant updatedAt
) {
    /**
     * Backwards-compatible constructor for Phase 1 & 2 tests.
     */
    public BackendServerResponse(
        Long id,
        Long websiteId,
        String name,
        String host,
        int port,
        int weight,
        boolean enabled,
        Instant createdAt,
        Instant updatedAt
    ) {
        this(id, websiteId, name, host, port, weight, enabled, HealthStatus.UNKNOWN, null, createdAt, updatedAt);
    }
}
