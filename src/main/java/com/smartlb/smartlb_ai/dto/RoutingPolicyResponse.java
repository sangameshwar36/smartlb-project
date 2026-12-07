package com.smartlb.smartlb_ai.dto;

import com.smartlb.smartlb_ai.enums.RoutingStrategy;

import java.time.Instant;

/**
 * Public response representing the routing policy for a website.
 */
public record RoutingPolicyResponse(
    Long id,
    Long websiteId,
    RoutingStrategy strategy,
    boolean enabled,
    Instant createdAt,
    Instant updatedAt
) {}
