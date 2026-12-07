package com.smartlb.smartlb_ai.dto.security;

import lombok.Builder;

import java.util.List;
import java.util.Map;

@Builder
public record SecurityPostureOverviewResponse(
    long totalActiveThreats,
    long blockedRequestsCount,
    long wafInterceptionsCount,
    double mfaAdoptionRatePercent,
    long activeSessionsCount,
    Map<String, Long> threatsBySeverity,
    Map<String, Long> wafEventsByType,
    List<String> activeSecurityNotices
) {}

