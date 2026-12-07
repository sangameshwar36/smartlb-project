package com.smartlb.smartlb_ai.dto.anomaly;

import com.smartlb.smartlb_ai.enums.CircuitBreakerState;

public record CircuitBreakerStatusResponse(
    Long backendId,
    String backendName,
    String host,
    int port,
    CircuitBreakerState state,
    int activeRequests
) {}
