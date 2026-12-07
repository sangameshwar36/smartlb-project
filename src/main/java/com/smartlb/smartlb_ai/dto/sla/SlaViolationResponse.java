package com.smartlb.smartlb_ai.dto.sla;

import com.smartlb.smartlb_ai.enums.AlertSeverity;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class SlaViolationResponse {
    private Long id;
    private Long slaConfigId;
    private Long tenantId;
    private Long websiteId;
    private String metricName;
    private Double actualValue;
    private Double targetValue;
    private AlertSeverity severity;
    private Instant violationStart;
    private Instant violationEnd;
    private String evidenceSummary;
    private Instant createdAt;
}

