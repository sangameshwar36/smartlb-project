package com.smartlb.smartlb_ai.dto.multicloud;

public record EdgeBackendTelemetry(
    String host,
    int port,
    boolean healthy,
    double latencyMs
) {}
