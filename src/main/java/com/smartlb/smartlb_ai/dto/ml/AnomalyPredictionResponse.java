package com.smartlb.smartlb_ai.dto.ml;

/**
 * Anomaly inference response from ML service.
 */
public record AnomalyPredictionResponse(
    Boolean isAnomaly,
    Double anomalyScore,
    String severity,
    Double confidence,
    String explanation,
    String modelVersion
) {
    public static AnomalyPredictionResponse normal(String reason) {
        return new AnomalyPredictionResponse(false, 0.1, "LOW", 0.9, reason, "fallback-rule");
    }

    public static AnomalyPredictionResponse anomalous(String severity, String reason) {
        return new AnomalyPredictionResponse(true, -0.25, severity, 0.85, reason, "fallback-rule");
    }
}
