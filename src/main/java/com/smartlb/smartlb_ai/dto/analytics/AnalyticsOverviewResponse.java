package com.smartlb.smartlb_ai.dto.analytics;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class AnalyticsOverviewResponse {
    private Long tenantId;
    private long totalRequests;
    private double requestsPerSec;
    private double peakRps;
    private Instant peakRpsTimestamp;
    private long successfulRequests;
    private long failedRequests;
    private double successPercentage;
    private double errorRatePercentage;
    private double avgLatencyMs;
    private double p50LatencyMs;
    private double p90LatencyMs;
    private double p95LatencyMs;
    private double p99LatencyMs;
    private long maxLatencyMs;
    private double availabilityPercentage;
    private long totalDowntimeSeconds;
    private int healthyBackends;
    private int unhealthyBackends;
    private int totalBackends;
    private long activeIncidents;
    private long openAlerts;
    private int activeReplicas;
    private Instant windowStart;
    private Instant windowEnd;
}

