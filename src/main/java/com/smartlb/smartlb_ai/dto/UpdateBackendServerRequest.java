package com.smartlb.smartlb_ai.dto;

import com.smartlb.smartlb_ai.validation.ValidHost;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request payload for modifying backend server configuration.
 */
public record UpdateBackendServerRequest(
    @NotBlank(message = "Server name is required")
    @Size(max = 150, message = "Server name must not exceed 150 characters")
    String name,

    @NotBlank(message = "Host is required")
    @ValidHost
    String host,

    @NotNull(message = "Port is required")
    @Min(value = 1, message = "Port must be at least 1")
    @Max(value = 65535, message = "Port must not exceed 65535")
    Integer port,

    @Min(value = 1, message = "Weight must be at least 1")
    @Max(value = 100, message = "Weight must not exceed 100")
    Integer weight,

    Boolean enabled
) {}
