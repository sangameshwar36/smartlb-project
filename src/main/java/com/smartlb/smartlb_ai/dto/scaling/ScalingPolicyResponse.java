package com.smartlb.smartlb_ai.dto.scaling;

import com.smartlb.smartlb_ai.entity.ScalingPolicy;

import java.time.Instant;

public record ScalingPolicyResponse(
    Long id,
    Long websiteId,
    Integer minReplicas,
    Integer maxReplicas,
    Integer desiredReplicas,
    Double scaleUpThresholdRps,
    Double scaleDownThresholdRps,
    Integer scaleUpCooldownSeconds,
    Integer scaleDownCooldownSeconds,
    Double targetRpsPerReplica,
    Double targetLatencyMs,
    Integer predictionHorizonMinutes,
    boolean predictiveScalingEnabled,
    boolean reactiveScalingEnabled,
    Integer maxScaleUpBatch,
    Integer maxScaleDownBatch,
    Instant lastScaleUpAt,
    Instant lastScaleDownAt,
    Instant updatedAt
) {
    public static ScalingPolicyResponse fromEntity(ScalingPolicy policy) {
        return new ScalingPolicyResponse(
            policy.getId(),
            policy.getWebsite() != null ? policy.getWebsite().getId() : null,
            policy.getMinReplicas(),
            policy.getMaxReplicas(),
            policy.getDesiredReplicas(),
            policy.getScaleUpThresholdRps(),
            policy.getScaleDownThresholdRps(),
            policy.getScaleUpCooldownSeconds(),
            policy.getScaleDownCooldownSeconds(),
            policy.getTargetRpsPerReplica(),
            policy.getTargetLatencyMs(),
            policy.getPredictionHorizonMinutes(),
            policy.isPredictiveScalingEnabled(),
            policy.isReactiveScalingEnabled(),
            policy.getMaxScaleUpBatch(),
            policy.getMaxScaleDownBatch(),
            policy.getLastScaleUpAt(),
            policy.getLastScaleDownAt(),
            policy.getUpdatedAt()
        );
    }
}
