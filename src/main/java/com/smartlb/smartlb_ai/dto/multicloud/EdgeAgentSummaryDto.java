package com.smartlb.smartlb_ai.dto.multicloud;

import com.smartlb.smartlb_ai.enums.EdgeAgentStatus;
import java.time.Instant;

public record EdgeAgentSummaryDto(
    Long id,
    String agentIdentifier,
    String name,
    String siteLabel,
    EdgeAgentStatus status,
    Double cpuUtilizationPct,
    Double memoryUtilizationPct,
    Integer localBackendsCount,
    Instant lastHeartbeatAt,
    Instant registeredAt
) {}
