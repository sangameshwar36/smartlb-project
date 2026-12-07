package com.smartlb.smartlb_ai.dto.federation;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FederationSyncPayload {
    private String sourceClusterId;
    private long timestamp;
    private Map<String, Long> vectorClock;
    // CRDT serialized states
    private Map<String, Map<String, Long>> rateLimitPositiveIncrements;
    private Map<String, Map<String, Long>> rateLimitNegativeDecrements;
    private Map<String, Long> trippedCircuitBreakersAddSet;
    private Map<String, Long> trippedCircuitBreakersRemoveSet;
    private Map<String, Long> ipBanListAddSet;
    private Map<String, Long> ipBanListRemoveSet;
}
