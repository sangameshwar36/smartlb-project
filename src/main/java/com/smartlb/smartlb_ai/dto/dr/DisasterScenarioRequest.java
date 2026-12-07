package com.smartlb.smartlb_ai.dto.dr;

import com.smartlb.smartlb_ai.enums.DisasterScenarioType;
import com.smartlb.smartlb_ai.enums.ThreatSeverity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

@Builder
public record DisasterScenarioRequest(
    @NotBlank(message = "Scenario code is required")
    String scenarioCode,

    @NotBlank(message = "Title is required")
    String title,

    @NotNull(message = "Scenario type is required")
    DisasterScenarioType scenarioType,

    ThreatSeverity severity,
    Long targetRtoSeconds,
    Long targetRpoSeconds,
    String detectionMethod,
    String recoveryProcedureRunbook,
    Boolean active
) {}

