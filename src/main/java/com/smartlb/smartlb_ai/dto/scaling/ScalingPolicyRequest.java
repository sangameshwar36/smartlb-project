package com.smartlb.smartlb_ai.dto.scaling;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ScalingPolicyRequest(
    @NotNull(message = "minReplicas is required")
    @Min(value = 1, message = "Minimum replicas cannot be less than 1")
    Integer minReplicas,

    @NotNull(message = "maxReplicas is required")
    @Min(value = 1, message = "Maximum replicas cannot be less than 1")
    Integer maxReplicas,

    @Min(value = 1, message = "Desired replicas cannot be less than 1")
    Integer desiredReplicas,

    @NotNull(message = "scaleUpThresholdRps is required")
    @Min(value = 0, message = "scaleUpThresholdRps cannot be negative")
    Double scaleUpThresholdRps,

    @NotNull(message = "scaleDownThresholdRps is required")
    @Min(value = 0, message = "scaleDownThresholdRps cannot be negative")
    Double scaleDownThresholdRps,

    @NotNull(message = "scaleUpCooldownSeconds is required")
    @Min(value = 0, message = "scaleUpCooldownSeconds cannot be negative")
    Integer scaleUpCooldownSeconds,

    @NotNull(message = "scaleDownCooldownSeconds is required")
    @Min(value = 0, message = "scaleDownCooldownSeconds cannot be negative")
    Integer scaleDownCooldownSeconds,

    @NotNull(message = "targetRpsPerReplica is required")
    @Min(value = 1, message = "targetRpsPerReplica must be at least 1")
    Double targetRpsPerReplica,

    @Min(value = 0, message = "targetLatencyMs cannot be negative")
    Double targetLatencyMs,

    @Min(value = 1, message = "predictionHorizonMinutes must be at least 1")
    Integer predictionHorizonMinutes,

    Boolean predictiveScalingEnabled,
    Boolean reactiveScalingEnabled,

    @Min(value = 1, message = "maxScaleUpBatch must be at least 1")
    Integer maxScaleUpBatch,

    @Min(value = 1, message = "maxScaleDownBatch must be at least 1")
    Integer maxScaleDownBatch
) {
    public void validate() {
        if (minReplicas != null && maxReplicas != null && maxReplicas < minReplicas) {
            throw new IllegalArgumentException("Maximum replicas (" + maxReplicas + ") cannot be less than minimum replicas (" + minReplicas + ")");
        }
        if (desiredReplicas != null && minReplicas != null && desiredReplicas < minReplicas) {
            throw new IllegalArgumentException("Desired replicas (" + desiredReplicas + ") cannot be less than minimum replicas (" + minReplicas + ")");
        }
        if (desiredReplicas != null && maxReplicas != null && desiredReplicas > maxReplicas) {
            throw new IllegalArgumentException("Desired replicas (" + desiredReplicas + ") cannot exceed maximum replicas (" + maxReplicas + ")");
        }
        if (scaleUpThresholdRps != null && scaleDownThresholdRps != null && scaleUpThresholdRps <= scaleDownThresholdRps) {
            throw new IllegalArgumentException("Scale-up threshold (" + scaleUpThresholdRps + " RPS) must be greater than scale-down threshold (" + scaleDownThresholdRps + " RPS)");
        }
    }
}
