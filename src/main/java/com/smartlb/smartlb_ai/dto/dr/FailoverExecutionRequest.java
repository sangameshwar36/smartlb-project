package com.smartlb.smartlb_ai.dto.dr;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

@Builder
public record FailoverExecutionRequest(
    @NotBlank(message = "Source region ID is required")
    String sourceRegionId,

    @NotBlank(message = "Target region ID is required")
    String targetRegionId,

    String reason,
    Boolean forceEmergencyFailover
) {}

