package com.smartlb.smartlb_ai.dto.analytics;

import com.smartlb.smartlb_ai.dto.anomaly.RecoveryExecutionResponse;
import com.smartlb.smartlb_ai.dto.scaling.ScalingEventResponse;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class InfrastructureAnalyticsResponse {
    private Long tenantId;
    private long jvmHeapUsedBytes;
    private long jvmHeapMaxBytes;
    private long jvmNonHeapUsedBytes;
    private long jvmUptimeSeconds;
    private int availableProcessors;
    private double systemCpuLoadPct;

    private int currentReplicas;
    private int minReplicas;
    private int maxReplicas;
    private double scalingSuccessRatePct;
    private List<ScalingEventResponse> recentScalingEvents;
    private List<RecoveryExecutionResponse> recentRecoveryActions;
    private ScalingImpact scalingImpact;

    @Data
    @Builder
    public static class ScalingImpact {
        private double preScalingAvgLatencyMs;
        private double postScalingAvgLatencyMs;
        private double preScalingErrorRatePct;
        private double postScalingErrorRatePct;
        private double preScalingRps;
        private double postScalingRps;
    }
}

