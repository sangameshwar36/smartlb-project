package com.smartlb.smartlb_ai.dto;

import com.smartlb.smartlb_ai.enums.TenantStatus;

import java.time.Instant;

/**
 * Safe response object for tenant data.
 * Internal fields such as membership details are excluded unless specifically needed.
 */
public record TenantResponse(
    Long id,
    String name,
    String slug,
    TenantStatus status,
    Instant createdAt,
    Instant updatedAt
) {}
