package com.smartlb.smartlb_ai.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload for toggling administrative enabled status of a backend server.
 */
public record UpdateBackendServerStatusRequest(
    @NotNull(message = "Enabled flag is required")
    Boolean enabled
) {}
