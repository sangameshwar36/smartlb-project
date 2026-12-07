package com.smartlb.smartlb_ai.dto.anomaly;

import com.smartlb.smartlb_ai.entity.RecoveryExecution;
import com.smartlb.smartlb_ai.enums.RecoveryActionType;
import com.smartlb.smartlb_ai.enums.RecoveryStatus;

import java.time.Instant;

public record RecoveryExecutionResponse(
    Long id,
    Long incidentId,
    Long tenantId,
    Long websiteId,
    Long backendId,
    RecoveryActionType actionType,
    RecoveryStatus status,
    String reason,
    String executionDetails,
    String failureReason,
    Instant startedAt,
    Instant completedAt
) {
    public static RecoveryExecutionResponse fromEntity(RecoveryExecution r) {
        return new RecoveryExecutionResponse(
            r.getId(),
            r.getIncidentId(),
            r.getTenantId(),
            r.getWebsiteId(),
            r.getBackendId(),
            r.getActionType(),
            r.getStatus(),
            r.getReason(),
            r.getExecutionDetails(),
            r.getFailureReason(),
            r.getStartedAt(),
            r.getCompletedAt()
        );
    }
}
