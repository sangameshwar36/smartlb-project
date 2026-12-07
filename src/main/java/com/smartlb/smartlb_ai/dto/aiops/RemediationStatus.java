package com.smartlb.smartlb_ai.dto.aiops;

/**
 * Incident remediation status states.
 */
public enum RemediationStatus {
    PROPOSED,
    PENDING_APPROVAL,
    EXECUTING,
    VERIFYING,
    RESOLVED,
    ROLLED_BACK,
    FAILED
}
