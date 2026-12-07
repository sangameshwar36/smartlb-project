package com.smartlb.smartlb_ai.dto.dr;

import com.smartlb.smartlb_ai.enums.DisasterScenarioType;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

@Builder
public record TriggerDrillRequest(
    @NotNull(message = "Scenario type is required")
    DisasterScenarioType scenarioType,

    String notes
) {}

