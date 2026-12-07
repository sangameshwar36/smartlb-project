package com.smartlb.smartlb_ai.dto.anomaly;

public record AnomalyOverviewResponse(
    long totalAnomalies,
    long criticalCount,
    long highCount,
    long mediumCount,
    long lowCount,
    long openIncidents,
    String mlModelVersion,
    boolean mlServiceAvailable
) {}
