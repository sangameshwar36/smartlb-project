package com.smartlb.smartlb_ai.dto.security;

import jakarta.validation.constraints.NotBlank;

public record RefreshTokenRequest(
    @NotBlank(message = "Refresh token cannot be blank")
    String refreshToken
) {}

