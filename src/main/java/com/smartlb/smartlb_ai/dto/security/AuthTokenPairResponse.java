package com.smartlb.smartlb_ai.dto.security;

import lombok.Builder;

@Builder
public record AuthTokenPairResponse(
    String accessToken,
    String refreshToken,
    String tokenType,
    long expiresInMs,
    String sessionUuid,
    boolean mfaRequired
) {}

