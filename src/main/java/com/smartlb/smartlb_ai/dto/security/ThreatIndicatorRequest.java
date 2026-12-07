package com.smartlb.smartlb_ai.dto.security;

import com.smartlb.smartlb_ai.enums.ThreatIndicatorType;
import com.smartlb.smartlb_ai.enums.ThreatSeverity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

@Builder
public record ThreatIndicatorRequest(
    @NotNull(message = "Indicator type is required")
    ThreatIndicatorType indicatorType,

    @NotBlank(message = "Indicator value is required")
    String indicatorValue,

    ThreatSeverity severity,
    Integer reputationScore,
    String source,
    String sourceFeedName,
    String description,
    Integer ttlMinutes
) {}

