package com.smartlb.smartlb_ai.dto.region;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegionCapacityResponse {
    private String regionId;
    private String name;
    private Double maxRpsCapacity;
    private Double currentRps;
    private Double availableRps;
    private Double capacityUtilizationPct;
    private Integer activeConnections;
    private Integer activeReplicas;
    private boolean canAcceptTraffic;
}

