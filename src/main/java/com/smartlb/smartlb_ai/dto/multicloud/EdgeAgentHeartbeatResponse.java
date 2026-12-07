package com.smartlb.smartlb_ai.dto.multicloud;

import com.smartlb.smartlb_ai.enums.EdgeAgentStatus;
import java.time.Instant;

public record EdgeAgentHeartbeatResponse(
    String agentIdentifier,
    EdgeAgentStatus status,
    Instant serverTime,
    int nextHeartbeatIntervalSec
) {}
