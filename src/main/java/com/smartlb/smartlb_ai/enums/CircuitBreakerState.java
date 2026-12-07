package com.smartlb.smartlb_ai.enums;

/**
 * Operational circuit-breaker state for upstream backend servers.
 */
public enum CircuitBreakerState {
    CLOSED,
    OPEN,
    HALF_OPEN
}
