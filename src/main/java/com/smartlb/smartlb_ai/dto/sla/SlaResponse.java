package com.smartlb.smartlb_ai.dto.sla;

import com.smartlb.smartlb_ai.enums.SlaStatus;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class SlaResponse {
    private Long id;
    private Long tenantId;
    private Long websiteId;
    private String websiteDomain;
    private String name;
    private String description;
    private Double targetAvailabilityPct;
    private Long maxLatencyMs;
    private Double targetLatencyPct;
    private Double maxErrorRatePct;
    private Long maxP95LatencyMs;
    private Long maxP99LatencyMs;
    private Integer measurementWindowHours;
    private boolean enabled;
    private SlaStatus currentStatus;
    private Double currentAvailabilityPct;
    private Double currentP95LatencyMs;
    private Double currentErrorRatePct;
    private Double remainingErrorBudgetPct;
    private Instant lastEvaluatedAt;
    private Instant createdAt;
    private Instant updatedAt;
}

