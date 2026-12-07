package com.smartlb.smartlb_ai.dto.scaling;

import com.smartlb.smartlb_ai.enums.ScalingDecisionType;
import com.smartlb.smartlb_ai.enums.ScalingTriggerType;

import java.time.Instant;

/**
 * Immutable decision record produced by the scaling decision engine.
 */
public record ScalingDecision(
    ScalingDecisionType decisionType,
    int currentReplicas,
    int proposedReplicas,
    String reason,
    ScalingTriggerType triggerType,
    Double triggeringMetricValue,
    Double predictedMetricValue,
    Instant timestamp,
    String safetyConstraint
) {
    public static ScalingDecision noAction(int replicas, String reason) {
        return new ScalingDecision(
            ScalingDecisionType.NO_ACTION, replicas, replicas, reason,
            null, null, null, Instant.now(), null
        );
    }

    public static ScalingDecision scaleUp(
        int current,
        int proposed,
        String reason,
        ScalingTriggerType trigger,
        Double metricVal,
        Double predVal
    ) {
        return new ScalingDecision(
            ScalingDecisionType.SCALE_UP, current, proposed, reason,
            trigger, metricVal, predVal, Instant.now(), null
        );
    }

    public static ScalingDecision scaleDown(
        int current,
        int proposed,
        String reason,
        ScalingTriggerType trigger,
        Double metricVal
    ) {
        return new ScalingDecision(
            ScalingDecisionType.SCALE_DOWN, current, proposed, reason,
            trigger, metricVal, null, Instant.now(), null
        );
    }

    public static ScalingDecision waitingForCooldown(int replicas, String reason, String constraint) {
        return new ScalingDecision(
            ScalingDecisionType.WAITING_FOR_COOLDOWN, replicas, replicas, reason,
            null, null, null, Instant.now(), constraint
        );
    }

    public static ScalingDecision blockedBySafety(int replicas, String reason, String constraint) {
        return new ScalingDecision(
            ScalingDecisionType.BLOCKED_BY_SAFETY_RULE, replicas, replicas, reason,
            null, null, null, Instant.now(), constraint
        );
    }

    public static ScalingDecision insufficientMetrics(int replicas, String reason) {
        return new ScalingDecision(
            ScalingDecisionType.INSUFFICIENT_METRICS, replicas, replicas, reason,
            null, null, null, Instant.now(), null
        );
    }
}
