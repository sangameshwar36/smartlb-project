package com.smartlb.smartlb_ai.service.scaling;

import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionResponse;
import com.smartlb.smartlb_ai.dto.scaling.ScalingDecision;
import com.smartlb.smartlb_ai.entity.ScalingPolicy;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.ScalingDecisionType;
import com.smartlb.smartlb_ai.enums.ScalingTriggerType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ScalingDecisionEngine Unit Tests")
class ScalingDecisionEngineTest {

    private ScalingDecisionEngine engine;
    private ScalingPolicy policy;

    @BeforeEach
    void setUp() {
        engine = new ScalingDecisionEngine();

        Website website = new Website();
        website.setId(10L);

        policy = new ScalingPolicy();
        policy.setId(1L);
        policy.setWebsite(website);
        policy.setMinReplicas(2);
        policy.setMaxReplicas(6);
        policy.setDesiredReplicas(2);
        policy.setScaleUpThresholdRps(20.0);
        policy.setScaleDownThresholdRps(5.0);
        policy.setScaleUpCooldownSeconds(180);
        policy.setScaleDownCooldownSeconds(300);
        policy.setTargetRpsPerReplica(10.0);
        policy.setTargetLatencyMs(200.0);
        policy.setPredictionHorizonMinutes(5);
        policy.setMaxScaleUpBatch(2);
        policy.setMaxScaleDownBatch(1);
        policy.setPredictiveScalingEnabled(true);
        policy.setReactiveScalingEnabled(true);
    }

    @Test
    @DisplayName("Should immediately scale up if healthy replicas are below configured minimum")
    void testBelowMinimumReplicasTriggersImmediateScaleUp() {
        ScalingEvaluationContext ctx = ScalingEvaluationContext.builder()
            .policy(policy)
            .currentHealthyReplicas(1) // policy.minReplicas = 2
            .currentDesiredReplicas(2)
            .observedRequestRate(2.0)
            .evaluationTime(Instant.now())
            .build();

        ScalingDecision decision = engine.evaluate(ctx);

        assertThat(decision.decisionType()).isEqualTo(ScalingDecisionType.SCALE_UP);
        assertThat(decision.proposedReplicas()).isEqualTo(2);
        assertThat(decision.triggerType()).isEqualTo(ScalingTriggerType.REACTIVE);
        assertThat(decision.reason()).contains("below minimum required");
    }

    @Test
    @DisplayName("Should trigger reactive scale-up when observed request rate exceeds threshold")
    void testReactiveScaleUpWhenRpsExceeded() {
        ScalingEvaluationContext ctx = ScalingEvaluationContext.builder()
            .policy(policy)
            .currentHealthyReplicas(2)
            .currentDesiredReplicas(2)
            .observedRequestRate(25.0) // > 20.0 RPS threshold
            .evaluationTime(Instant.now())
            .build();

        ScalingDecision decision = engine.evaluate(ctx);

        assertThat(decision.decisionType()).isEqualTo(ScalingDecisionType.SCALE_UP);
        // target needed is ceil(25 / 10) = 3 replicas, bounded by current (2) + maxScaleUpBatch (2) = 4
        assertThat(decision.proposedReplicas()).isEqualTo(3);
        assertThat(decision.triggerType()).isEqualTo(ScalingTriggerType.REACTIVE);
        assertThat(decision.reason()).contains("exceeded scale-up threshold");
    }

    @Test
    @DisplayName("Should respect maxScaleUpBatch limit during large traffic surges")
    void testMaxScaleUpBatchEnforced() {
        ScalingEvaluationContext ctx = ScalingEvaluationContext.builder()
            .policy(policy)
            .currentHealthyReplicas(2)
            .currentDesiredReplicas(2)
            .observedRequestRate(100.0) // Requires 10 replicas, but maxReplicas=6, batch=2
            .evaluationTime(Instant.now())
            .build();

        ScalingDecision decision = engine.evaluate(ctx);

        assertThat(decision.decisionType()).isEqualTo(ScalingDecisionType.SCALE_UP);
        // 2 + maxScaleUpBatch (2) = 4 replicas
        assertThat(decision.proposedReplicas()).isEqualTo(4);
    }

    @Test
    @DisplayName("Should block scale-up when maximum replica limit is reached")
    void testBlockedByMaxReplicaLimit() {
        ScalingEvaluationContext ctx = ScalingEvaluationContext.builder()
            .policy(policy)
            .currentHealthyReplicas(6) // at maxReplicas=6
            .currentDesiredReplicas(6)
            .observedRequestRate(80.0)
            .evaluationTime(Instant.now())
            .build();

        ScalingDecision decision = engine.evaluate(ctx);

        assertThat(decision.decisionType()).isEqualTo(ScalingDecisionType.BLOCKED_BY_SAFETY_RULE);
        assertThat(decision.safetyConstraint()).isEqualTo("MAX_REPLICAS_LIMIT");
        assertThat(decision.proposedReplicas()).isEqualTo(6);
    }

    @Test
    @DisplayName("Should defer scale-up when in scale-up cooldown window")
    void testScaleUpDeferredByCooldown() {
        Instant now = Instant.now();
        policy.setLastScaleUpAt(now.minusSeconds(60)); // Cooldown is 180s, only 60s elapsed

        ScalingEvaluationContext ctx = ScalingEvaluationContext.builder()
            .policy(policy)
            .currentHealthyReplicas(2)
            .currentDesiredReplicas(2)
            .observedRequestRate(30.0)
            .evaluationTime(now)
            .build();

        ScalingDecision decision = engine.evaluate(ctx);

        assertThat(decision.decisionType()).isEqualTo(ScalingDecisionType.WAITING_FOR_COOLDOWN);
        assertThat(decision.safetyConstraint()).isEqualTo("SCALE_UP_COOLDOWN");
    }

    @Test
    @DisplayName("Should trigger proactive predictive scale-up from valid forecast")
    void testProactivePredictiveScaleUp() {
        Instant now = Instant.now();
        WorkloadPredictionResponse prediction = WorkloadPredictionResponse.builder()
            .tenantId(1L)
            .websiteId(10L)
            .predictedRequestRate(35.0) // 35 / 10 = 4 replicas
            .confidenceLower(30.0)
            .confidenceUpper(40.0)
            .surgeDetected(false)
            .predictedAt(now)
            .expiresAt(now.plusSeconds(300))
            .build();

        ScalingEvaluationContext ctx = ScalingEvaluationContext.builder()
            .policy(policy)
            .currentHealthyReplicas(2)
            .currentDesiredReplicas(2)
            .observedRequestRate(10.0) // Current load is steady (10 RPS)
            .latestPrediction(prediction)
            .evaluationTime(now)
            .build();

        ScalingDecision decision = engine.evaluate(ctx);

        assertThat(decision.decisionType()).isEqualTo(ScalingDecisionType.SCALE_UP);
        assertThat(decision.triggerType()).isEqualTo(ScalingTriggerType.PREDICTIVE);
        assertThat(decision.proposedReplicas()).isEqualTo(4);
        assertThat(decision.reason()).contains("Workload forecast");
    }

    @Test
    @DisplayName("Should ignore stale or expired predictions without failing reactive scaling")
    void testExpiredPredictionIgnored() {
        Instant now = Instant.now();
        WorkloadPredictionResponse expiredPrediction = WorkloadPredictionResponse.builder()
            .tenantId(1L)
            .websiteId(10L)
            .predictedRequestRate(50.0)
            .predictedAt(now.minusSeconds(600))
            .expiresAt(now.minusSeconds(60)) // Expired!
            .build();

        ScalingEvaluationContext ctx = ScalingEvaluationContext.builder()
            .policy(policy)
            .currentHealthyReplicas(3)
            .currentDesiredReplicas(3)
            .observedRequestRate(12.0) // Steady workload
            .latestPrediction(expiredPrediction)
            .evaluationTime(now)
            .build();

        ScalingDecision decision = engine.evaluate(ctx);

        assertThat(decision.decisionType()).isEqualTo(ScalingDecisionType.NO_ACTION);
        assertThat(decision.reason()).contains("steady-state");
    }

    @Test
    @DisplayName("Should ignore invalid or non-finite predictions safely")
    void testInvalidPredictionIgnored() {
        Instant now = Instant.now();
        WorkloadPredictionResponse invalidPrediction = WorkloadPredictionResponse.builder()
            .tenantId(1L)
            .websiteId(10L)
            .predictedRequestRate(Double.NaN)
            .predictedAt(now)
            .expiresAt(now.plusSeconds(300))
            .build();

        ScalingEvaluationContext ctx = ScalingEvaluationContext.builder()
            .policy(policy)
            .currentHealthyReplicas(2)
            .currentDesiredReplicas(2)
            .observedRequestRate(10.0)
            .latestPrediction(invalidPrediction)
            .evaluationTime(now)
            .build();

        ScalingDecision decision = engine.evaluate(ctx);

        assertThat(decision.decisionType()).isEqualTo(ScalingDecisionType.NO_ACTION);
    }

    @Test
    @DisplayName("Should trigger safe scale-down when workload is sustained below threshold")
    void testSafeScaleDownBelowThreshold() {
        Instant now = Instant.now();
        policy.setLastScaleUpAt(now.minusSeconds(400));
        policy.setLastScaleDownAt(now.minusSeconds(400));

        ScalingEvaluationContext ctx = ScalingEvaluationContext.builder()
            .policy(policy)
            .currentHealthyReplicas(4)
            .currentDesiredReplicas(4)
            .observedRequestRate(2.0) // < 5.0 RPS scaleDownThreshold
            .metricsAvailable(true)
            .evaluationTime(now)
            .build();

        ScalingDecision decision = engine.evaluate(ctx);

        assertThat(decision.decisionType()).isEqualTo(ScalingDecisionType.SCALE_DOWN);
        // current (4) - maxScaleDownBatch (1) = 3
        assertThat(decision.proposedReplicas()).isEqualTo(3);
        assertThat(decision.triggerType()).isEqualTo(ScalingTriggerType.REACTIVE);
    }

    @Test
    @DisplayName("Should suppress scale-down when telemetry metrics are unavailable")
    void testSuppressScaleDownWhenMetricsUnavailable() {
        Instant now = Instant.now();
        policy.setLastScaleUpAt(now.minusSeconds(400));

        ScalingEvaluationContext ctx = ScalingEvaluationContext.builder()
            .policy(policy)
            .currentHealthyReplicas(4)
            .currentDesiredReplicas(4)
            .observedRequestRate(0.0)
            .metricsAvailable(false) // Missing telemetry!
            .evaluationTime(now)
            .build();

        ScalingDecision decision = engine.evaluate(ctx);

        assertThat(decision.decisionType()).isEqualTo(ScalingDecisionType.INSUFFICIENT_METRICS);
        assertThat(decision.proposedReplicas()).isEqualTo(4);
    }

    @Test
    @DisplayName("Should never scale down below minimum healthy replicas or 1")
    void testNeverScaleDownBelowMinimum() {
        ScalingEvaluationContext ctx = ScalingEvaluationContext.builder()
            .policy(policy)
            .currentHealthyReplicas(2) // policy.minReplicas = 2
            .currentDesiredReplicas(2)
            .observedRequestRate(0.0)
            .metricsAvailable(true)
            .evaluationTime(Instant.now())
            .build();

        ScalingDecision decision = engine.evaluate(ctx);

        assertThat(decision.decisionType()).isEqualTo(ScalingDecisionType.NO_ACTION);
        assertThat(decision.reason()).contains("at configured minimum");
    }

    @Test
    @DisplayName("Should suppress scale-down if prediction anticipates an upcoming surge")
    void testSuppressScaleDownWhenSurgePredicted() {
        Instant now = Instant.now();
        policy.setLastScaleUpAt(now.minusSeconds(400));
        policy.setLastScaleDownAt(now.minusSeconds(400));

        WorkloadPredictionResponse upcomingSurge = WorkloadPredictionResponse.builder()
            .tenantId(1L)
            .websiteId(10L)
            .predictedRequestRate(32.0) // Needs 4 replicas
            .surgeDetected(true)
            .predictedAt(now)
            .expiresAt(now.plusSeconds(300))
            .build();

        ScalingEvaluationContext ctx = ScalingEvaluationContext.builder()
            .policy(policy)
            .currentHealthyReplicas(4)
            .currentDesiredReplicas(4)
            .observedRequestRate(1.0) // Current instantaneous traffic is low
            .metricsAvailable(true)
            .latestPrediction(upcomingSurge)
            .evaluationTime(now)
            .build();

        ScalingDecision decision = engine.evaluate(ctx);

        assertThat(decision.decisionType()).isEqualTo(ScalingDecisionType.NO_ACTION);
        assertThat(decision.reason()).contains("Scale-down suppressed because workload forecast");
    }
}
