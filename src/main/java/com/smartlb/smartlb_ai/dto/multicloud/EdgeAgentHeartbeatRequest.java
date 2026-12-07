package com.smartlb.smartlb_ai.dto.multicloud;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

public record EdgeAgentHeartbeatRequest(
    @NotBlank(message = "Agent identifier is required")
    String agentIdentifier,

    String siteLabel,
    Double cpuUtilizationPct,
    Double memoryUtilizationPct,
    List<EdgeBackendTelemetry> localBackends
) {}
