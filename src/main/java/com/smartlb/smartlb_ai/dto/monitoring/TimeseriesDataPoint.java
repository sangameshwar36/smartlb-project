package com.smartlb.smartlb_ai.dto.monitoring;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder
public class TimeseriesDataPoint {
    private final Instant timestamp;
    private final long totalRequests;
    private final long successfulRequests;
    private final long error4xxCount;
    private final long error5xxCount;
    private final long timeoutCount;
    private final long connectionFailureCount;
    private final double requestsPerSec;
    private final double avgLatencyMs;
    private final double p95LatencyMs;
}
