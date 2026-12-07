package com.smartlb.smartlb_ai.dto;

import jakarta.validation.constraints.Size;

/**
 * Request body for PUT /api/v1/tenants/{tenantId} — update mutable tenant fields.
 *
 * <p>All fields are optional (null means "no change").
 * Status and slug cannot be changed via this endpoint.
 */
public record UpdateTenantRequest(

    @Size(min = 2, max = 200, message = "Tenant name must be between 2 and 200 characters")
    String name
) {}
