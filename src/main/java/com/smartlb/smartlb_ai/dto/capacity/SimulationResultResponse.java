package com.smartlb.smartlb_ai.dto.capacity;

import com.smartlb.smartlb_ai.enums.OverloadRisk;
import com.smartlb.smartlb_ai.enums.SimulationScenarioType;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

@Builder
public record SimulationResultResponse(
    SimulationScenarioType scenarioType,
    String scenarioDescription,
    int baselineInstances,
    int projectedInstances,
    double baselineCapacityRps,
    double projectedCapacityRps,
    double projectedDemandRps,
    double projectedHeadroomPercent,
    OverloadRisk overloadRisk,
    BigDecimal estimatedMonthlyCostBaseline,
    BigDecimal estimatedMonthlyCostProjected,
    BigDecimal costDifference,
    String currency,
    String expectedScalingActions,
    String reliabilityRisk, // LOW, MEDIUM, HIGH, CRITICAL
    List<String> assumptions,
    double confidence
) {}

