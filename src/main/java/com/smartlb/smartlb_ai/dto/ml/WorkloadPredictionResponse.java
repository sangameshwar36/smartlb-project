package com.smartlb.smartlb_ai.dto.ml;

import java.time.Instant;

/**
 * Prediction response returned by the Python ML service.
 */
public record WorkloadPredictionResponse(
    Long tenantId,
    Long websiteId,
    Double predictedRequestRate,
    Double confidenceLower,
    Double confidenceUpper,
    Boolean surgeDetected,
    Instant predictedAt,
    Instant expiresAt,
    String modelVersion
) {
    public boolean isExpired() {
        return expiresAt != null && Instant.now().isAfter(expiresAt);
    }

    public Long getTenantId() { return tenantId; }
    public Long getWebsiteId() { return websiteId; }
    public Double getPredictedRequestRate() { return predictedRequestRate; }
    public Double getConfidenceLower() { return confidenceLower; }
    public Double getConfidenceUpper() { return confidenceUpper; }
    public Boolean getSurgeDetected() { return surgeDetected; }
    public Instant getPredictedAt() { return predictedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public String getModelVersion() { return modelVersion; }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long tenantId;
        private Long websiteId;
        private Double predictedRequestRate;
        private Double confidenceLower;
        private Double confidenceUpper;
        private Boolean surgeDetected;
        private Instant predictedAt;
        private Instant expiresAt;
        private String modelVersion;

        public Builder tenantId(Long tenantId) { this.tenantId = tenantId; return this; }
        public Builder websiteId(Long websiteId) { this.websiteId = websiteId; return this; }
        public Builder predictedRequestRate(Double predictedRequestRate) { this.predictedRequestRate = predictedRequestRate; return this; }
        public Builder confidenceLower(Double confidenceLower) { this.confidenceLower = confidenceLower; return this; }
        public Builder confidenceUpper(Double confidenceUpper) { this.confidenceUpper = confidenceUpper; return this; }
        public Builder surgeDetected(Boolean surgeDetected) { this.surgeDetected = surgeDetected; return this; }
        public Builder predictedAt(Instant predictedAt) { this.predictedAt = predictedAt; return this; }
        public Builder expiresAt(Instant expiresAt) { this.expiresAt = expiresAt; return this; }
        public Builder modelVersion(String modelVersion) { this.modelVersion = modelVersion; return this; }

        public WorkloadPredictionResponse build() {
            return new WorkloadPredictionResponse(
                tenantId, websiteId, predictedRequestRate, confidenceLower,
                confidenceUpper, surgeDetected, predictedAt, expiresAt, modelVersion
            );
        }
    }
}
