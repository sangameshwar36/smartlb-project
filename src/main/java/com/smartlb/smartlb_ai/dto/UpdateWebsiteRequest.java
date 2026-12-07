package com.smartlb.smartlb_ai.dto;

import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for updating an existing website.
 * Domain is immutable to avoid routing re-registration inconsistencies.
 */
public record UpdateWebsiteRequest(
    @NotBlank(message = "Website name is required")
    @Size(max = 200, message = "Website name must not exceed 200 characters")
    String name,

    @Size(max = 500, message = "Description must not exceed 500 characters")
    String description,

    WebsiteStatus status
) {}
