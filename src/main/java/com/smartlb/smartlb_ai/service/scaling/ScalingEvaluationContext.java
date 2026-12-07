package com.smartlb.smartlb_ai.service.scaling;

import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionResponse;
import com.smartlb.smartlb_ai.entity.ScalingPolicy;

import java.time.Instant;

/**
 * Context container holding all telemetry, prediction, and policy inputs
 * required for an auto-scaling evaluation cycle.
 */
public record ScalingEvaluationContext(
    ScalingPolicy policy,
    int currentHealthyReplicas,
    int currentDesiredReplicas,
    double observedRequestRate,
    int activeRequests,
    double avgLatencyMs,
    double p95LatencyMs,
    double errorRatePercent,
    boolean metricsAvailable,
    WorkloadPredictionResponse latestPrediction,
    Instant evaluationTime
) {
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private ScalingPolicy policy;
        private int currentHealthyReplicas;
        private int currentDesiredReplicas;
        private double observedRequestRate;
        private int activeRequests;
        private double avgLatencyMs;
        private double p95LatencyMs;
        private double errorRatePercent;
        private boolean metricsAvailable = true;
        private WorkloadPredictionResponse latestPrediction;
        private Instant evaluationTime;

        public Builder policy(ScalingPolicy policy) { this.policy = policy; return this; }
        public Builder currentHealthyReplicas(int replicas) { this.currentHealthyReplicas = replicas; return this; }
        public Builder currentDesiredReplicas(int replicas) { this.currentDesiredReplicas = replicas; return this; }
        public Builder observedRequestRate(double rate) { this.observedRequestRate = rate; return this; }
        public Builder activeRequests(int active) { this.activeRequests = active; return this; }
        public Builder avgLatencyMs(double latency) { this.avgLatencyMs = latency; return this; }
        public Builder p95LatencyMs(double p95) { this.p95LatencyMs = p95; return this; }
        public Builder errorRatePercent(double errorRate) { this.errorRatePercent = errorRate; return this; }
        public Builder metricsAvailable(boolean available) { this.metricsAvailable = available; return this; }
        public Builder latestPrediction(WorkloadPredictionResponse pred) { this.latestPrediction = pred; return this; }
        public Builder evaluationTime(Instant time) { this.evaluationTime = time; return this; }

        public ScalingEvaluationContext build() {
            if (evaluationTime == null) {
                evaluationTime = Instant.now();
            }
            return new ScalingEvaluationContext(
                policy, currentHealthyReplicas, currentDesiredReplicas,
                observedRequestRate, activeRequests, avgLatencyMs,
                p95LatencyMs, errorRatePercent, metricsAvailable,
                latestPrediction, evaluationTime
            );
        }
    }
}
