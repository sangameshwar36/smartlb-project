package com.smartlb.smartlb_ai.dto.monitoring;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;

@Getter
@Builder
public class MonitoringOverviewResponse {
    private final Long tenantId;
    private final long totalRequests;
    private final long successfulRequests;
    private final long error4xxCount;
    private final long error5xxCount;
    private final long timeoutCount;
    private final long connectionFailureCount;
    private final double successPercentage;
    private final double errorRatePercentage;
    private final double requestsPerSec;
    private final double avgLatencyMs;
    private final double p50LatencyMs;
    private final double p95LatencyMs;
    private final double p99LatencyMs;

    private final int totalWebsites;
    private final int totalServers;
    private final int healthyServers;
    private final int unhealthyServers;
    private final int unknownServers;

    // JVM / System telemetry
    private final long jvmHeapUsedBytes;
    private final long jvmHeapMaxBytes;
    private final long jvmUptimeSeconds;
    private final int availableProcessors;

    private final Instant queryWindowStart;
    private final Instant queryWindowEnd;
}
