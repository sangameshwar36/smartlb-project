package com.smartlb.smartlb_ai.dto.analytics;

import com.smartlb.smartlb_ai.enums.CircuitBreakerState;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class BackendAnalyticsResponse {
    private Long backendId;
    private String name;
    private String host;
    private int port;
    private Long websiteId;
    private String websiteDomain;
    private int weight;
    private boolean enabled;
    private HealthStatus healthStatus;
    private CircuitBreakerState circuitBreakerState;
    private int activeRequests;
    private long totalRequests;
    private double requestSharePct;
    private double avgLatencyMs;
    private double p95LatencyMs;
    private long errorRequests;
    private double errorRatePct;
    private double availabilityPct;
    private long healthCheckFailures;
}

