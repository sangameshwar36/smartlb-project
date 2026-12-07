package com.smartlb.smartlb_ai.dto.security;

import com.smartlb.smartlb_ai.enums.SessionStatus;
import lombok.Builder;

import java.time.Instant;

@Builder
public record UserSessionResponse(
    String sessionUuid,
    Long userId,
    String userEmail,
    String clientIp,
    String userAgent,
    String deviceInfo,
    SessionStatus status,
    Instant createdAt,
    Instant lastActivityAt,
    Instant expiresAt
) {}

