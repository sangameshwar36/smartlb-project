package com.smartlb.smartlb_ai.dto.dr;

import com.smartlb.smartlb_ai.enums.DisasterScenarioType;
import com.smartlb.smartlb_ai.enums.ThreatSeverity;
import lombok.Builder;

import java.time.Instant;

@Builder
public record DisasterScenarioResponse(
    Long id,
    String scenarioCode,
    String title,
    DisasterScenarioType scenarioType,
    ThreatSeverity severity,
    long targetRtoSeconds,
    long targetRpoSeconds,
    String detectionMethod,
    String recoveryProcedureRunbook,
    boolean active,
    Instant createdAt,
    Instant updatedAt
) {}

