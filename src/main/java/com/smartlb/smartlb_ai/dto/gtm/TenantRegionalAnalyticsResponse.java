package com.smartlb.smartlb_ai.dto.gtm;

import lombok.*;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TenantRegionalAnalyticsResponse {
    private Long tenantId;
    private Long websiteId;
    private String primaryRegionId;
    private String activeRoutingStrategy;
    private Map<String, Long> requestsByRegion;
    private Map<String, Double> latencyByRegionMs;
    private Map<String, Double> availabilityByRegionPct;
    private List<FailoverEventResponse> recentFailovers;
}

