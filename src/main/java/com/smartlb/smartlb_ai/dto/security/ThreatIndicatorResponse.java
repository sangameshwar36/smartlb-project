package com.smartlb.smartlb_ai.dto.security;

import com.smartlb.smartlb_ai.enums.ThreatIndicatorType;
import com.smartlb.smartlb_ai.enums.ThreatSeverity;
import lombok.Builder;

import java.time.Instant;

@Builder
public record ThreatIndicatorResponse(
    String indicatorUuid,
    ThreatIndicatorType indicatorType,
    String indicatorValue,
    ThreatSeverity severity,
    int reputationScore,
    String source,
    String sourceFeedName,
    String description,
    Instant firstObservedAt,
    Instant lastObservedAt,
    Instant expiresAt,
    boolean active
) {}

