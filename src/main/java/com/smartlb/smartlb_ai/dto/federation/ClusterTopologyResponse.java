package com.smartlb.smartlb_ai.dto.federation;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClusterTopologyResponse {
    private String localClusterId;
    private String localRegionName;
    private Instant timestamp;
    private List<ClusterPeer> peers;
    private Map<String, Double> globalTrafficAllocation;
    private Map<String, Long> localVectorClock;
    private Map<String, Object> crdtMetrics;
}
