package com.smartlb.smartlb_ai.dto.capacity;

import lombok.Builder;

import java.util.List;
import java.util.Map;

@Builder
public record InfrastructureOverviewResponse(
    long totalRegisteredResources,
    long activeResources,
    long staleTelemetryResources,
    double allocatedCpuCores,
    long allocatedMemoryMb,
    long allocatedStorageGb,
    double averageObservedCpuPercent,
    double averageObservedMemoryPercent,
    Map<String, Long> resourcesByRegion,
    Map<String, Long> resourcesByType,
    Map<String, Long> resourcesByProvider,
    List<String> staleTelemetryWarnings
) {}

