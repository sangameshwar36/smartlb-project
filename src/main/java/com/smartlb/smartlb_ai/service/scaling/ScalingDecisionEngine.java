package com.smartlb.smartlb_ai.service.scaling;

import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionResponse;
import com.smartlb.smartlb_ai.dto.scaling.ScalingDecision;
import com.smartlb.smartlb_ai.entity.ScalingPolicy;
import com.smartlb.smartlb_ai.enums.ScalingTriggerType;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Deterministic scaling decision engine combining proactive predictive forecasts
 * and reactive real-time telemetry with comprehensive safety constraints and cooldowns.
 */
@Component
public class ScalingDecisionEngine {

    /**
     * Evaluates the current operational state against policy rules and returns an explicit decision.
     */
    public ScalingDecision evaluate(ScalingEvaluationContext context) {
        if (context == null || context.policy() == null) {
            return ScalingDecision.noAction(0, "No scaling policy or evaluation context provided");
        }

        ScalingPolicy policy = context.policy();
        int healthyReplicas = context.currentHealthyReplicas();
        Instant now = context.evaluationTime() != null ? context.evaluationTime() : Instant.now();

        // -------------------------------------------------------------
        // SAFETY RULE 1: Enforce configured minimum healthy replicas
        // -------------------------------------------------------------
        if (healthyReplicas < policy.getMinReplicas()) {
            int target = policy.getMinReplicas();
            return ScalingDecision.scaleUp(
                healthyReplicas,
                target,
                "Healthy replica count (" + healthyReplicas + ") is below minimum required replicas (" + policy.getMinReplicas() + ")",
                ScalingTriggerType.REACTIVE,
                context.observedRequestRate(),
                null
            );
        }

        // -------------------------------------------------------------
        // SAFETY RULE 2: Current replicas exceed configured maximum
        // -------------------------------------------------------------
        if (healthyReplicas > policy.getMaxReplicas()) {
            if (isScaleDownInCooldown(policy, now)) {
                return ScalingDecision.waitingForCooldown(
                    healthyReplicas,
                    "Current replicas (" + healthyReplicas + ") exceed maximum (" + policy.getMaxReplicas() + ") but scale-down cooldown is active",
                    "SCALE_DOWN_COOLDOWN"
                );
            }
            int target = Math.max(policy.getMaxReplicas(), healthyReplicas - policy.getMaxScaleDownBatch());
            return ScalingDecision.scaleDown(
                healthyReplicas,
                target,
                "Current replicas (" + healthyReplicas + ") exceed configured maximum limit (" + policy.getMaxReplicas() + ")",
                ScalingTriggerType.REACTIVE,
                context.observedRequestRate()
            );
        }

        // -------------------------------------------------------------
        // 3. REACTIVE SCALE-UP EVALUATION
        // -------------------------------------------------------------
        if (policy.isReactiveScalingEnabled()) {
            boolean rpsExceeded = context.observedRequestRate() >= policy.getScaleUpThresholdRps();
            boolean latencyExceeded = policy.getTargetLatencyMs() != null
                && policy.getTargetLatencyMs() > 0
                && context.metricsAvailable()
                && context.avgLatencyMs() >= policy.getTargetLatencyMs();

            if (rpsExceeded || latencyExceeded) {
                if (healthyReplicas >= policy.getMaxReplicas()) {
                    return ScalingDecision.blockedBySafety(
                        healthyReplicas,
                        "Observed workload exceeded scale-up threshold ("
                            + String.format("%.2f", context.observedRequestRate()) + " RPS >= " + policy.getScaleUpThresholdRps() + " RPS) but maximum replica limit ("
                            + policy.getMaxReplicas() + ") is already reached",
                        "MAX_REPLICAS_LIMIT"
                    );
                }

                if (isScaleUpInCooldown(policy, now)) {
                    return ScalingDecision.waitingForCooldown(
                        healthyReplicas,
                        "Workload requires scale-up but scale-up cooldown is currently active",
                        "SCALE_UP_COOLDOWN"
                    );
                }

                double targetPerReplica = Math.max(1.0, policy.getTargetRpsPerReplica());
                int calculatedReplicas = (int) Math.ceil(context.observedRequestRate() / targetPerReplica);
                int proposed = Math.min(
                    policy.getMaxReplicas(),
                    Math.min(healthyReplicas + policy.getMaxScaleUpBatch(), Math.max(healthyReplicas + 1, calculatedReplicas))
                );

                String triggerMsg = rpsExceeded
                    ? "Observed workload (" + String.format("%.2f", context.observedRequestRate()) + " RPS) exceeded scale-up threshold (" + policy.getScaleUpThresholdRps() + " RPS)"
                    : "Average response latency (" + String.format("%.1f", context.avgLatencyMs()) + " ms) exceeded target (" + policy.getTargetLatencyMs() + " ms)";

                return ScalingDecision.scaleUp(
                    healthyReplicas,
                    proposed,
                    triggerMsg,
                    ScalingTriggerType.REACTIVE,
                    context.observedRequestRate(),
                    null
                );
            }
        }

        // -------------------------------------------------------------
        // 4. PROACTIVE PREDICTIVE SCALE-UP EVALUATION
        // -------------------------------------------------------------
        if (policy.isPredictiveScalingEnabled()) {
            WorkloadPredictionResponse prediction = context.latestPrediction();
            if (isValidPrediction(prediction)) {
                double effectivePredictedRps = prediction.getPredictedRequestRate();
                if (Boolean.TRUE.equals(prediction.getSurgeDetected())
                    && prediction.getConfidenceUpper() != null
                    && prediction.getConfidenceUpper() > effectivePredictedRps) {
                    effectivePredictedRps = prediction.getConfidenceUpper();
                }

                double targetPerReplica = Math.max(1.0, policy.getTargetRpsPerReplica());
                int requiredReplicas = (int) Math.ceil(effectivePredictedRps / targetPerReplica);

                if (requiredReplicas > healthyReplicas) {
                    if (healthyReplicas >= policy.getMaxReplicas()) {
                        return ScalingDecision.blockedBySafety(
                            healthyReplicas,
                            "Workload forecast (" + String.format("%.2f", effectivePredictedRps) + " RPS) requires " + requiredReplicas
                                + " replicas, but maximum replica limit (" + policy.getMaxReplicas() + ") is already reached",
                            "MAX_REPLICAS_LIMIT"
                        );
                    }

                    if (isScaleUpInCooldown(policy, now)) {
                        return ScalingDecision.waitingForCooldown(
                            healthyReplicas,
                            "Workload forecast requires scale-up but scale-up cooldown is active",
                            "SCALE_UP_COOLDOWN"
                        );
                    }

                    int proposed = Math.min(
                        policy.getMaxReplicas(),
                        Math.min(healthyReplicas + policy.getMaxScaleUpBatch(), requiredReplicas)
                    );

                    if (proposed > healthyReplicas) {
                        return ScalingDecision.scaleUp(
                            healthyReplicas,
                            proposed,
                            "Workload forecast (" + String.format("%.2f", effectivePredictedRps) + " RPS) indicates imminent capacity deficit; proactive scale-up to " + proposed + " replicas",
                            ScalingTriggerType.PREDICTIVE,
                            context.observedRequestRate(),
                            effectivePredictedRps
                        );
                    }
                }
            }
        }

        // -------------------------------------------------------------
        // 5. REACTIVE SCALE-DOWN EVALUATION
        // -------------------------------------------------------------
        if (policy.isReactiveScalingEnabled()) {
            if (healthyReplicas <= policy.getMinReplicas()) {
                return ScalingDecision.noAction(
                    healthyReplicas,
                    "Current healthy replicas (" + healthyReplicas + ") at configured minimum (" + policy.getMinReplicas() + ")"
                );
            }

            if (!context.metricsAvailable()) {
                return ScalingDecision.insufficientMetrics(
                    healthyReplicas,
                    "Scale-down safely suppressed because telemetry metrics are missing or unavailable"
                );
            }

            // Cooldown check for scale-down: wait if recent scale-up or scale-down occurred
            if (isScaleDownInCooldown(policy, now)) {
                return ScalingDecision.waitingForCooldown(
                    healthyReplicas,
                    "Workload is eligible for scale-down but scale-down cooldown is currently active",
                    "SCALE_DOWN_COOLDOWN"
                );
            }

            // Cooldown protection following recent scale-up
            if (isScaleUpInCooldown(policy, now)) {
                return ScalingDecision.waitingForCooldown(
                    healthyReplicas,
                    "Scale-down suppressed to prevent rapid oscillation following recent scale-up",
                    "SCALE_UP_COOLDOWN"
                );
            }

            if (context.observedRequestRate() < policy.getScaleDownThresholdRps()) {
                // Guard: If prediction is active and forecasts high demand soon, do not scale down!
                if (policy.isPredictiveScalingEnabled() && isValidPrediction(context.latestPrediction())) {
                    double forecastRate = context.latestPrediction().getPredictedRequestRate();
                    int forecastNeeded = (int) Math.ceil(forecastRate / Math.max(1.0, policy.getTargetRpsPerReplica()));
                    if (forecastNeeded >= healthyReplicas) {
                        return ScalingDecision.noAction(
                            healthyReplicas,
                            "Scale-down suppressed because workload forecast predicts future demand of "
                                + String.format("%.2f", forecastRate) + " RPS requiring " + forecastNeeded + " replicas"
                        );
                    }
                }

                // Guard: Do not scale down if active concurrent requests are elevated
                if (context.activeRequests() > healthyReplicas * 10) {
                    return ScalingDecision.noAction(
                        healthyReplicas,
                        "Scale-down suppressed because in-flight active concurrency (" + context.activeRequests() + ") remains high"
                    );
                }

                int proposed = Math.max(policy.getMinReplicas(), healthyReplicas - policy.getMaxScaleDownBatch());
                // Critical safety rule: NEVER terminate the final healthy backend (must be >= 1)
                proposed = Math.max(1, proposed);

                if (proposed < healthyReplicas) {
                    return ScalingDecision.scaleDown(
                        healthyReplicas,
                        proposed,
                        "Observed workload (" + String.format("%.2f", context.observedRequestRate()) + " RPS) has remained below scale-down threshold (" + policy.getScaleDownThresholdRps() + " RPS)",
                        ScalingTriggerType.REACTIVE,
                        context.observedRequestRate()
                    );
                }
            }
        }

        // -------------------------------------------------------------
        // 6. STEADY-STATE: Workload matches capacity
        // -------------------------------------------------------------
        return ScalingDecision.noAction(
            healthyReplicas,
            "Workload (" + String.format("%.2f", context.observedRequestRate()) + " RPS) is within steady-state capacity bounds ["
                + policy.getScaleDownThresholdRps() + " - " + policy.getScaleUpThresholdRps() + " RPS]"
        );
    }

    private boolean isScaleUpInCooldown(ScalingPolicy policy, Instant now) {
        if (policy.getLastScaleUpAt() == null || policy.getScaleUpCooldownSeconds() == null || policy.getScaleUpCooldownSeconds() <= 0) {
            return false;
        }
        Instant cooldownEnd = policy.getLastScaleUpAt().plusSeconds(policy.getScaleUpCooldownSeconds());
        return now.isBefore(cooldownEnd);
    }

    private boolean isScaleDownInCooldown(ScalingPolicy policy, Instant now) {
        if (policy.getLastScaleDownAt() == null || policy.getScaleDownCooldownSeconds() == null || policy.getScaleDownCooldownSeconds() <= 0) {
            return false;
        }
        Instant cooldownEnd = policy.getLastScaleDownAt().plusSeconds(policy.getScaleDownCooldownSeconds());
        return now.isBefore(cooldownEnd);
    }

    private boolean isValidPrediction(WorkloadPredictionResponse prediction) {
        if (prediction == null) {
            return false;
        }
        if (prediction.isExpired()) {
            return false;
        }
        Double rate = prediction.getPredictedRequestRate();
        if (rate == null || Double.isNaN(rate) || Double.isInfinite(rate) || rate < 0) {
            return false;
        }
        return true;
    }
}
