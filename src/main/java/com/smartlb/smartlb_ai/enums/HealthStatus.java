package com.smartlb.smartlb_ai.enums;

/**
 * Operational health status of an upstream backend server,
 * determined continuously by the active health monitoring subsystem.
 */
public enum HealthStatus {
    /** Newly registered server; not yet verified by an active health probe. */
    UNKNOWN,

    /** Active health probes succeeded; eligible to receive forwarded traffic. */
    HEALTHY,

    /** Consecutive health probe failures exceeded threshold; excluded from routing. */
    UNHEALTHY
}
