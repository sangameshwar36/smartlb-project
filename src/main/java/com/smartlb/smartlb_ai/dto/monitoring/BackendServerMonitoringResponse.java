package com.smartlb.smartlb_ai.dto.monitoring;

import com.smartlb.smartlb_ai.enums.HealthStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder
public class BackendServerMonitoringResponse {
    private final Long id;
    private final String name;
    private final String host;
    private final int port;
    private final int weight;
    private final boolean enabled;
    private final HealthStatus healthStatus;
    private final int activeRequests;
    private final long totalRequests;
    private final long errorRequests;
    private final double errorRatePercentage;
    private final double avgLatencyMs;
    private final double p95LatencyMs;
    private final Instant lastHealthCheckAt;
}
