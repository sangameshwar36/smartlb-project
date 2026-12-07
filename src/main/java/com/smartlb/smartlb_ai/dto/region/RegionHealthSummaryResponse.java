package com.smartlb.smartlb_ai.dto.region;

import com.smartlb.smartlb_ai.enums.RegionStatus;
import lombok.*;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegionHealthSummaryResponse {
    private String regionId;
    private String name;
    private RegionStatus status;
    private Double avgLatencyMs;
    private Double errorRatePct;
    private Integer consecutiveFailures;
    private Instant lastChecked;
    private boolean dependencyHealth; // Actuator, DB, ML
    private String healthDetails;
}

