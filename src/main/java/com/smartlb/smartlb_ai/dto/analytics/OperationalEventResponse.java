package com.smartlb.smartlb_ai.dto.analytics;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class OperationalEventResponse {
    private String id;
    private Long sourceId;
    private String eventType; // ANOMALY, INCIDENT, CIRCUIT_BREAKER, HEALTH_TRANSITION, SCALING, RECOVERY, SLA_VIOLATION
    private Long tenantId;
    private Long websiteId;
    private String websiteDomain;
    private Long backendId;
    private String backendName;
    private String severity; // INFO, WARNING, CRITICAL
    private String title;
    private String description;
    private Instant timestamp;
}

