package com.smartlb.smartlb_ai.dto.availability;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AvailabilitySummaryResponse {
    private Long tenantId;
    private Long websiteId;

    // Standard intervals
    private double dailyAvailabilityPct;
    private long dailyDowntimeSeconds;

    private double weeklyAvailabilityPct;
    private long weeklyDowntimeSeconds;

    private double monthlyAvailabilityPct;
    private long monthlyDowntimeSeconds;

    private double rolling30dAvailabilityPct;
    private long rolling30dDowntimeSeconds;

    // Service tier breakdowns
    private double backendAvailabilityPct;
    private double websiteAvailabilityPct;
    private double proxyAvailabilityPct;
    private double endToEndAvailabilityPct;

    // Probe telemetry
    private long totalProbes;
    private long failedProbes;
    private double dataCompletenessPct;
    private int incidentCount;
}

