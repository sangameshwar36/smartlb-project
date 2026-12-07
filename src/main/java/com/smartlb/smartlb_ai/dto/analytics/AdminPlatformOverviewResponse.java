package com.smartlb.smartlb_ai.dto.analytics;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

@Data
@Builder
public class AdminPlatformOverviewResponse {
    private long totalTenants;
    private long activeTenants;
    private long totalWebsites;
    private long totalBackends;
    private long healthyBackends;
    private long unhealthyBackends;
    private long totalRequests;
    private double requestsPerSec;
    private double platformErrorRatePct;
    private double platformAvailabilityPct;
    private long activeIncidents;
    private long openAlerts;
    private long totalScalingEvents;
    private long totalRecoveryExecutions;
    private Map<String, Object> systemMetrics;
}

