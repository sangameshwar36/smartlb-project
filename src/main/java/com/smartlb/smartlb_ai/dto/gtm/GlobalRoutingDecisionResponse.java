package com.smartlb.smartlb_ai.dto.gtm;

import com.smartlb.smartlb_ai.enums.GlobalRoutingStrategy;
import lombok.*;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GlobalRoutingDecisionResponse {
    private String selectedRegionId;
    private String selectedRegionName;
    private String publicEntryPoint;
    private GlobalRoutingStrategy strategyApplied;
    private String decisionReason;
    private boolean isFailoverRoute;
    private String clientIp;
    private Double measuredLatencyMs;
    private Instant decisionTimestamp;
}

