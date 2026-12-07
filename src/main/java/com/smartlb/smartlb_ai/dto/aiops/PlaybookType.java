package com.smartlb.smartlb_ai.dto.aiops;

/**
 * Closed-loop autonomous remediation playbook types.
 */
public enum PlaybookType {
    UPSTREAM_POOL_DEGRADATION,
    ML_MODEL_DRIFT_SURGE,
    CANARY_ERROR_SPIKE,
    DDOS_BOT_FLOOD,
    REGIONAL_CLUSTER_DEGRADATION
}
