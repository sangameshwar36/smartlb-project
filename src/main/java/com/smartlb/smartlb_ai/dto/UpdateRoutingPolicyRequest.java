package com.smartlb.smartlb_ai.dto;

import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import jakarta.validation.constraints.NotNull;

/**
 * Request payload for configuring routing policy on a website.
 */
public record UpdateRoutingPolicyRequest(
    @NotNull(message = "Routing strategy is required")
    RoutingStrategy strategy,

    Boolean enabled
) {}
