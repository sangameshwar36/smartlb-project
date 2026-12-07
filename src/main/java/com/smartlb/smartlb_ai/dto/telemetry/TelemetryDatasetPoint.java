package com.smartlb.smartlb_ai.dto.telemetry;

import java.time.Instant;

/**
 * Supervised historical observation point representing chronological time-series load for a website.
 */
public record TelemetryDatasetPoint(
    Instant timestamp,
    Long tenantId,
    Long websiteId,
    long totalRequests,
    double requestsPerSec,
    double avgLatencyMs,
    double errorRatePercent,
    boolean isSynthetic
) {
    public Instant getTimestamp() { return timestamp; }
    public Long getTenantId() { return tenantId; }
    public Long getWebsiteId() { return websiteId; }
    public long getTotalRequests() { return totalRequests; }
    public double getRequestsPerSec() { return requestsPerSec; }
    public double getAvgLatencyMs() { return avgLatencyMs; }
    public double getErrorRatePercent() { return errorRatePercent; }
    public boolean isSynthetic() { return isSynthetic; }
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Instant timestamp;
        private Long tenantId;
        private Long websiteId;
        private long totalRequests;
        private double requestsPerSec;
        private double avgLatencyMs;
        private double errorRatePercent;
        private boolean isSynthetic;

        public Builder timestamp(Instant timestamp) { this.timestamp = timestamp; return this; }
        public Builder tenantId(Long tenantId) { this.tenantId = tenantId; return this; }
        public Builder websiteId(Long websiteId) { this.websiteId = websiteId; return this; }
        public Builder totalRequests(long totalRequests) { this.totalRequests = totalRequests; return this; }
        public Builder requestsPerSec(double requestsPerSec) { this.requestsPerSec = requestsPerSec; return this; }
        public Builder avgLatencyMs(double avgLatencyMs) { this.avgLatencyMs = avgLatencyMs; return this; }
        public Builder errorRatePercent(double errorRatePercent) { this.errorRatePercent = errorRatePercent; return this; }
        public Builder isSynthetic(boolean isSynthetic) { this.isSynthetic = isSynthetic; return this; }

        public TelemetryDatasetPoint build() {
            return new TelemetryDatasetPoint(
                timestamp, tenantId, websiteId, totalRequests, requestsPerSec,
                avgLatencyMs, errorRatePercent, isSynthetic
            );
        }
    }
}
