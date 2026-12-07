package com.smartlb.smartlb_ai.dto.capacity;

import com.smartlb.smartlb_ai.enums.ForecastHorizon;
import com.smartlb.smartlb_ai.enums.OverloadRisk;
import lombok.Builder;

import java.time.Instant;
import java.util.List;

@Builder
public record CapacityForecastResponse(
    Long websiteId,
    String websiteDomain,
    ForecastHorizon horizon,
    Instant windowStart,
    Instant windowEnd,
    double expectedDemandRps,
    double peakDemandRps,
    long predictedRequests,
    int currentHealthyInstances,
    int requiredInstances,
    Double measuredAvailableCapacityRps,
    Double capacityHeadroomPercent,
    OverloadRisk overloadRisk,
    String confidence, // HIGH, MEDIUM, LOW, UNAVAILABLE
    double expectedComputeCores,
    long expectedMemoryMb,
    boolean shortageWarning,
    List<String> analysisNotes
) {}

