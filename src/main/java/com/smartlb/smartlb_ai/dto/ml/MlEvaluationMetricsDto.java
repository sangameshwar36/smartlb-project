package com.smartlb.smartlb_ai.dto.ml;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MlEvaluationMetricsDto {
    private String activeModelVersion;
    private String shadowModelVersion;
    private int activeSampleCount;
    private int shadowSampleCount;
    private double activeMae;
    private double shadowMae;
    private double activeMape;
    private double shadowMape;
    private double maeDeltaPercent;
    private boolean autoPromoted;
    private boolean driftDetected;
    private boolean shadowEligibleForPromotion;
}
