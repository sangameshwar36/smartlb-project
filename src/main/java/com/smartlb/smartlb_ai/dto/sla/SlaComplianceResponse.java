package com.smartlb.smartlb_ai.dto.sla;

import com.smartlb.smartlb_ai.enums.SlaStatus;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

@Data
@Builder
public class SlaComplianceResponse {
    private Long slaConfigId;
    private Long tenantId;
    private Long websiteId;
    private String slaName;
    private SlaStatus status;
    private Instant windowStart;
    private Instant windowEnd;
    private Double targetAvailabilityPct;
    private Double actualAvailabilityPct;
    private Long targetLatencyMs;
    private Double targetLatencyCompliancePct;
    private Double actualLatencyCompliancePct;
    private Double maxErrorRatePct;
    private Double actualErrorRatePct;
    private Long maxP95LatencyMs;
    private Double actualP95LatencyMs;
    private Long maxP99LatencyMs;
    private Double actualP99LatencyMs;
    private Long totalRequests;
    private Long failedRequests;
    private Long downtimeSeconds;
    private Double remainingErrorBudgetPct;
    private String complianceSummary;
    private Instant evaluatedAt;
    private List<SlaViolationResponse> recentViolations;
}

