package com.smartlb.smartlb_ai.dto.compliance;

import java.time.Instant;
import java.util.Map;

public record CompliancePostureSummaryDto(
    Long tenantId,
    double overallScorePercent,
    int totalControls,
    int passedCount,
    int warnCount,
    int failedCount,
    Map<String, Map<String, Object>> frameworkSummaries,
    Instant evaluatedAt
) {}
