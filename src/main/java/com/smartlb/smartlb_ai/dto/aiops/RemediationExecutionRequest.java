package com.smartlb.smartlb_ai.dto.aiops;

import lombok.Builder;

/**
 * Request to execute or approve remediation.
 */
@Builder
public record RemediationExecutionRequest(
    String incidentId,
    String approvedBy,
    Boolean forceExecute
) {
    public boolean isForceExecute() {
        return Boolean.TRUE.equals(forceExecute);
    }
}
