package com.smartlb.smartlb_ai.dto.multicloud;

import com.smartlb.smartlb_ai.enums.EdgeAgentStatus;

public record EdgeAgentRegistrationResponse(
    String agentIdentifier,
    String name,
    String siteLabel,
    EdgeAgentStatus status,
    String rawToken,
    String launchCommand
) {}
