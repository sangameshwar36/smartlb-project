package com.smartlb.smartlb_ai.dto.ml;

/**
 * Request payload sent to Python ML service for unsupervised anomaly inference.
 */
public record AnomalyPredictionRequest(
    Long tenantId,
    Long websiteId,
    Long backendId,
    Double rps,
    Double avgLatencyMs,
    Double p95LatencyMs,
    Double errorRatePercent,
    Integer activeRequests,
    Double baselineRps,
    Double baselineLatencyMs
) {
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long tenantId;
        private Long websiteId;
        private Long backendId;
        private Double rps = 0.0;
        private Double avgLatencyMs = 0.0;
        private Double p95LatencyMs;
        private Double errorRatePercent = 0.0;
        private Integer activeRequests = 0;
        private Double baselineRps;
        private Double baselineLatencyMs;

        public Builder tenantId(Long tenantId) { this.tenantId = tenantId; return this; }
        public Builder websiteId(Long websiteId) { this.websiteId = websiteId; return this; }
        public Builder backendId(Long backendId) { this.backendId = backendId; return this; }
        public Builder rps(Double rps) { this.rps = rps; return this; }
        public Builder avgLatencyMs(Double latency) { this.avgLatencyMs = latency; return this; }
        public Builder p95LatencyMs(Double p95) { this.p95LatencyMs = p95; return this; }
        public Builder errorRatePercent(Double errorRate) { this.errorRatePercent = errorRate; return this; }
        public Builder activeRequests(Integer active) { this.activeRequests = active; return this; }
        public Builder baselineRps(Double baseRps) { this.baselineRps = baseRps; return this; }
        public Builder baselineLatencyMs(Double baseLat) { this.baselineLatencyMs = baseLat; return this; }

        public AnomalyPredictionRequest build() {
            return new AnomalyPredictionRequest(
                tenantId, websiteId, backendId, rps, avgLatencyMs,
                p95LatencyMs, errorRatePercent, activeRequests,
                baselineRps, baselineLatencyMs
            );
        }
    }
}
