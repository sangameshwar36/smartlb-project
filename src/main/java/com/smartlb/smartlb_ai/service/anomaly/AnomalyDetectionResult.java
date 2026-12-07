package com.smartlb.smartlb_ai.service.anomaly;

import com.smartlb.smartlb_ai.enums.AnomalyCategory;
import com.smartlb.smartlb_ai.enums.AnomalyDetectionSource;
import com.smartlb.smartlb_ai.enums.AnomalySeverity;

/**
 * Result produced by the anomaly scoring engine.
 */
public record AnomalyDetectionResult(
    boolean isAnomaly,
    boolean insufficientData,
    AnomalyCategory category,
    AnomalySeverity severity,
    AnomalyDetectionSource detectionSource,
    String metricName,
    Double observedValue,
    Double baselineValue,
    Double deviationPercent,
    String explanation,
    String recommendedAction,
    String modelVersion
) {
    public static AnomalyDetectionResult normal() {
        return new AnomalyDetectionResult(
            false, false, null, AnomalySeverity.LOW, AnomalyDetectionSource.RULE_BASED,
            "ALL", 0.0, 0.0, 0.0, "Operational metrics within normal baseline distribution",
            "NO_ACTION", null
        );
    }

    public static AnomalyDetectionResult insufficient() {
        return new AnomalyDetectionResult(
            false, true, null, AnomalySeverity.LOW, AnomalyDetectionSource.RULE_BASED,
            "BASELINE", 0.0, 0.0, 0.0, "Insufficient historical telemetry to establish confident baseline",
            "AWAIT_TELEMETRY", null
        );
    }

    public static AnomalyDetectionResult anomaly(
        AnomalyCategory category,
        AnomalySeverity severity,
        AnomalyDetectionSource source,
        String metric,
        Double observed,
        Double baseline,
        Double deviation,
        String explanation,
        String recommendedAction,
        String modelVersion
    ) {
        return new AnomalyDetectionResult(
            true, false, category, severity, source, metric,
            observed, baseline, deviation, explanation, recommendedAction, modelVersion
        );
    }
}
