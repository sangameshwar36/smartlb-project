package com.smartlb.smartlb_ai.enums;

/**
 * Lifecycle states of an automated or manual regional failover workflow.
 */
public enum FailoverStatus {
    DETECTED,
    VALIDATING,
    INITIATED,
    IN_PROGRESS,
    SUCCEEDED,
    FAILED,
    REVERSED
}

