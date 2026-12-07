package com.smartlb.smartlb_ai.dto.scaling;

import com.smartlb.smartlb_ai.enums.ScalingDecisionType;
import com.smartlb.smartlb_ai.enums.ScalingOperationStatus;

import java.time.Instant;

public record ScalingStatusResponse(
    Long websiteId,
    int desiredReplicas,
    int runningReplicas,
    int healthyReplicas,
    int minReplicas,
    int maxReplicas,
    ScalingDecisionType latestDecisionType,
    String latestDecisionReason,
    ScalingOperationStatus latestOperationStatus,
    Instant latestOperationTimestamp
) {}
