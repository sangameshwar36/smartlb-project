package com.smartlb.smartlb_ai.dto.developer;

import com.smartlb.smartlb_ai.enums.ApiKeyScope;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record ApiKeyCreateRequest(
    @NotBlank(message = "API key name is required")
    @Size(max = 100, message = "Name must not exceed 100 characters")
    String name,

    @Size(max = 255, message = "Description must not exceed 255 characters")
    String description,

    @NotEmpty(message = "At least one scope must be selected")
    Set<ApiKeyScope> scopes,

    Integer expiresInDays,

    Double rateLimitRps
) {}

