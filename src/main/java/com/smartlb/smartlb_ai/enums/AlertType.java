package com.smartlb.smartlb_ai.enums;

/**
 * Categorical type of an operational or SLA alert.
 */
public enum AlertType {
    SLA_BREACH,
    SLA_AT_RISK,
    AVAILABILITY_DEGRADED,
    LATENCY_EXCEEDED,
    ERROR_RATE_EXCEEDED,
    CAPACITY_LIMIT,
    SCALING_FAILURE,
    RECOVERY_FAILURE,
    FINOPS_SPEND_ANOMALY,
    ML_MODEL_DRIFT
}

