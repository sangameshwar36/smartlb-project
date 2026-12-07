package com.smartlb.smartlb_ai.dto.availability;

import com.smartlb.smartlb_ai.enums.PeriodType;
import com.smartlb.smartlb_ai.enums.ServiceType;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class AvailabilityHistoryPoint {
    private Instant windowStart;
    private Instant windowEnd;
    private PeriodType periodType;
    private ServiceType serviceType;
    private double availabilityPct;
    private long downtimeSeconds;
    private long uptimeSeconds;
    private long failedProbes;
    private double dataCompletenessPct;
}

