package com.smartlb.smartlb_ai.enums;

/**
 * Root cause or mechanism that triggered a regional failover event.
 */
public enum FailoverTrigger {
    HEALTH_CHECK_FAILURE,
    LATENCY_SPIKE,
    CAPACITY_EXHAUSTION,
    MANUAL_OVERRIDE,
    MAINTENANCE
}

