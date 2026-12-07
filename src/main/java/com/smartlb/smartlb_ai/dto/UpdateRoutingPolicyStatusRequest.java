package com.smartlb.smartlb_ai.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload for toggling the enabled status of a routing policy.
 */
public record UpdateRoutingPolicyStatusRequest(
    @NotNull(message = "Enabled flag is required")
    Boolean enabled
) {}
