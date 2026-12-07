package com.smartlb.smartlb_ai.dto.compliance;

import java.time.Instant;

public record ComplianceControlDto(
    String controlId,
    ComplianceFramework framework,
    String name,
    String description,
    ControlStatus status,
    String evidence,
    String remediation,
    Instant lastEvaluatedAt
) {}
