package com.smartlb.smartlb_ai.service.telemetry;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

/**
 * Raw measurement collected from a single proxied HTTP request.
 */
@Getter
@Builder
public class RequestTelemetryEvent {
    private final Long tenantId;
    private final Long websiteId;
    private final Long backendId;
    private final String httpMethod;
    private final int statusCode;
    private final long latencyMs;
    private final boolean success;
    private final boolean timeout;
    private final boolean connectionFailure;
    private final Instant timestamp;
}
