package com.smartlb.smartlb_ai.dto.edgerule;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BotStatsResponse {
    private long totalEvaluatedRequests;
    private long blockedBotRequests;
    private long challengedRequests;
    private long rateLimitedRequests;
    private double botTrafficPercentage;
    private Map<String, Long> topDetectedBotSignatures;
    private Map<String, Long> topTriggeredRules;
}
