package com.smartlb.smartlb_ai.dto.multicloud;

import java.util.List;
import java.util.Map;

public record MultiCloudFleetSummaryDto(
    List<EdgeAgentSummaryDto> edgeAgents,
    Map<String, Object> cloudDistribution,
    int totalAgentsOnline,
    int totalAgentsStale,
    int totalAgentsRevoked
) {}
