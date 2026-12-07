package com.smartlb.smartlb_ai.dto.ml;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MlModelDriftResponse {
    private boolean driftDetected;
    private String status; // HEALTHY, MODEL_DRIFT_DETECTED
    private int sampleCount;
    private double currentMae;
    private double currentMape;
    private double baselineMae;
    private double thresholdMae;
    private double psi;
    private double driftRatio;
    private String evaluatedAt;
}
