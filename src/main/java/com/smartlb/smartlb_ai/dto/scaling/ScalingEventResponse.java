package com.smartlb.smartlb_ai.dto.scaling;

import com.smartlb.smartlb_ai.entity.ScalingEvent;
import com.smartlb.smartlb_ai.enums.ScalingOperationStatus;
import com.smartlb.smartlb_ai.enums.ScalingTriggerType;

import java.time.Instant;

public record ScalingEventResponse(
    Long id,
    Long tenantId,
    Long websiteId,
    Integer previousReplicas,
    Integer targetReplicas,
    Integer finalReplicas,
    ScalingTriggerType triggerType,
    String decisionReason,
    ScalingOperationStatus status,
    String failureReason,
    Instant createdAt,
    Instant completedAt
) {
    public static ScalingEventResponse fromEntity(ScalingEvent event) {
        return new ScalingEventResponse(
            event.getId(),
            event.getTenantId(),
            event.getWebsiteId(),
            event.getPreviousReplicas(),
            event.getTargetReplicas(),
            event.getFinalReplicas(),
            event.getTriggerType(),
            event.getDecisionReason(),
            event.getStatus(),
            event.getFailureReason(),
            event.getCreatedAt(),
            event.getCompletedAt()
        );
    }
}
