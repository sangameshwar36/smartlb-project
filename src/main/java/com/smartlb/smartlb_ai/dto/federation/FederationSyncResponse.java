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
public class FederationSyncResponse {
    private boolean acknowledged;
    private String targetClusterId;
    private Instant processedAt;
    private Map<String, Long> syncedVectorClock;
    private long replicationLagMs;
    private Map<String, ClusterPeerStatus> clusterStatuses;
}
