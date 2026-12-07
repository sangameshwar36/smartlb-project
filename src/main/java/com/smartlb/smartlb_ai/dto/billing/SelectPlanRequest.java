package com.smartlb.smartlb_ai.dto.billing;

import jakarta.validation.constraints.NotBlank;

public record SelectPlanRequest(
    @NotBlank(message = "Plan key is required")
    String planKey
) {}

