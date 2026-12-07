package com.smartlb.smartlb_ai.dto.analytics;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AdminTenantSummaryResponse {
    private Long tenantId;
    private String tenantName;
    private String slug;
    private String plan;
    private int websiteCount;
    private int backendCount;
    private long totalRequests;
    private double requestsPerSec;
    private double errorRatePct;
    private double avgLatencyMs;
    private double availabilityPct;
    private String operationalStatus;
    private String slaStatus;
}

