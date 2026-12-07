package com.smartlb.smartlb_ai.dto.analytics;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

@Data
@Builder
public class PerformanceAnalyticsResponse {
    private Long tenantId;
    private double avgLatencyMs;
    private double p50LatencyMs;
    private double p90LatencyMs;
    private double p95LatencyMs;
    private double p99LatencyMs;
    private long maxLatencyMs;
    private List<LatencyDataPoint> latencyTimeseries;
    private List<SlowBackendInfo> slowBackends;
    private PeriodComparison comparison;
    private Instant windowStart;
    private Instant windowEnd;

    @Data
    @Builder
    public static class LatencyDataPoint {
        private Instant timestamp;
        private double avgLatencyMs;
        private double p50LatencyMs;
        private double p90LatencyMs;
        private double p95LatencyMs;
        private double p99LatencyMs;
        private long totalRequests;
    }

    @Data
    @Builder
    public static class SlowBackendInfo {
        private Long backendId;
        private String backendName;
        private String host;
        private int port;
        private double avgLatencyMs;
        private double p95LatencyMs;
        private double errorRatePct;
        private long totalRequests;
    }

    @Data
    @Builder
    public static class PeriodComparison {
        private long currentRequests;
        private long previousRequests;
        private Double requestChangePct;

        private double currentAvgLatencyMs;
        private double previousAvgLatencyMs;
        private Double latencyChangePct;

        private double currentErrorRatePct;
        private double previousErrorRatePct;
        private Double errorRateChangePct;
    }
}

