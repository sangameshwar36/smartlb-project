package com.smartlb.smartlb_ai.dto.developer;

import com.smartlb.smartlb_ai.enums.ApiKeyScope;

import java.time.Instant;
import java.util.Set;

public record ApiKeyResponse(
    Long id,
    Long tenantId,
    String name,
    String description,
    String keyPrefix,
    Set<ApiKeyScope> scopes,
    Double rateLimitRps,
    Instant expiresAt,
    boolean revoked,
    Instant lastUsedAt,
    Instant createdAt
) {}

