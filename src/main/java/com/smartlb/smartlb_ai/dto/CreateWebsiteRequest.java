package com.smartlb.smartlb_ai.dto;

import com.smartlb.smartlb_ai.validation.ValidDomain;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for registering a new website under a tenant.
 */
public record CreateWebsiteRequest(
    @NotBlank(message = "Website name is required")
    @Size(max = 200, message = "Website name must not exceed 200 characters")
    String name,

    @NotBlank(message = "Domain is required")
    @ValidDomain
    String domain,

    @Size(max = 500, message = "Description must not exceed 500 characters")
    String description
) {}
