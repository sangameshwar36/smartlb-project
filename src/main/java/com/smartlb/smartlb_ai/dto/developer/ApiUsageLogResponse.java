package com.smartlb.smartlb_ai.dto.developer;

import java.time.Instant;

public record ApiUsageLogResponse(
    Long id,
    Long apiKeyId,
    String endpoint,
    String httpMethod,
    int httpStatus,
    long latencyMs,
    boolean rateLimitExceeded,
    Instant timestamp
) {}

