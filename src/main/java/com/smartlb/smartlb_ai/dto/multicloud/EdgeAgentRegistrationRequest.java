package com.smartlb.smartlb_ai.dto.multicloud;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EdgeAgentRegistrationRequest(
    @NotBlank(message = "Agent name is required")
    @Size(max = 100, message = "Agent name must not exceed 100 characters")
    String name,

    @NotBlank(message = "Site/datacenter label is required")
    @Size(max = 100, message = "Site label must not exceed 100 characters")
    String siteLabel
) {}
