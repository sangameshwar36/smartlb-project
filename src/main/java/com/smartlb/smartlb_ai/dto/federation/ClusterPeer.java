package com.smartlb.smartlb_ai.dto.federation;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClusterPeer {
    private String clusterId;
    private String regionName;
    private String endpointUrl;
    private ClusterPeerStatus status;
    private double activeTrafficSharePercent;
    private long replicationLagMs;
    private Instant lastHeartbeat;
    private Map<String, Long> vectorClock;
}
