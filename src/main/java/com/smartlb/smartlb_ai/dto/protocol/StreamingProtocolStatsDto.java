package com.smartlb.smartlb_ai.dto.protocol;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Real-time streaming protocol telemetry statistics.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StreamingProtocolStatsDto {
    private int activeWebSocketTunnels;
    private int activeSseStreams;
    private int activeGrpcStreams;
    private int totalActiveStreams;
    private long totalBytesUpstream;
    private long totalBytesDownstream;
    private long protocolUpgradeRejections;
    private Map<String, Integer> activeStreamsByBackend;
}
