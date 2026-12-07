package com.smartlb.smartlb_ai.dto.capacity;

import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.enums.SimulationScenarioType;
import lombok.Builder;

@Builder
public record SimulationRequest(
    Long websiteId,
    Long tenantId,
    SimulationScenarioType scenarioType,
    Double trafficMultiplier, // e.g. 1.5, 2.0
    Integer simulatedFailedBackendsCount,
    String simulatedFailedRegion,
    Integer simulatedMinReplicas,
    CloudProvider targetCloudProvider
) {}

