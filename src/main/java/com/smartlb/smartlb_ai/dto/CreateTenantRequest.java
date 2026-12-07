package com.smartlb.smartlb_ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request body for POST /api/v1/tenants — create a new tenant.
 */
public record CreateTenantRequest(

    @NotBlank(message = "Tenant name is required")
    @Size(min = 2, max = 200, message = "Tenant name must be between 2 and 200 characters")
    String name,

    @NotBlank(message = "Tenant slug is required")
    @Size(min = 2, max = 100, message = "Slug must be between 2 and 100 characters")
    @Pattern(
        regexp = "^[a-z0-9][a-z0-9-]*[a-z0-9]$",
        message = "Slug must contain only lowercase letters, digits, and hyphens, and must not start or end with a hyphen"
    )
    String slug
) {}
