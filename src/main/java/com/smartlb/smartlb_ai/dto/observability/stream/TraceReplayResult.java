package com.smartlb.smartlb_ai.dto.observability.stream;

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
public class TraceReplayResult {
    private String traceId;
    private Long tenantId;
    private Instant replayedAt;

    // Captured historical outcome
    private String originalAction;
    private String originalTargetBackend;
    private int originalStatusCode;
    private long originalLatencyMs;

    // Simulated replayed outcome against current rules/algorithms
    private String replayedAction;
    private String replayedTargetBackend;
    private int replayedStatusCode;
    private long simulatedLatencyMs;
    private String matchedEdgeRule;
    private String verdict; // IDENTICAL, POLICY_BLOCKED, REROUTED, LATENCY_IMPROVED
    private String diffSummary;
    private Map<String, Object> simulationDetails;
}
