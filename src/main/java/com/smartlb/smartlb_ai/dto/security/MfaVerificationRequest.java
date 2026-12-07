package com.smartlb.smartlb_ai.dto.security;

import jakarta.validation.constraints.NotBlank;

public record MfaVerificationRequest(
    @NotBlank(message = "Verification code cannot be blank")
    String code
) {}

