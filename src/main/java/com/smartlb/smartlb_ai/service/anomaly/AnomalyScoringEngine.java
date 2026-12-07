package com.smartlb.smartlb_ai.service.anomaly;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.ml.AnomalyPredictionResponse;
import com.smartlb.smartlb_ai.enums.AnomalyCategory;
import com.smartlb.smartlb_ai.enums.AnomalyDetectionSource;
import com.smartlb.smartlb_ai.enums.AnomalySeverity;
import org.springframework.stereotype.Component;

/**
 * Deterministic scoring engine evaluating operational telemetry against
 * statistical baselines and unsupervised ML model inference.
 */
@Component
public class AnomalyScoringEngine {

    private final SmartLbProperties properties;

    public AnomalyScoringEngine(SmartLbProperties properties) {
        this.properties = properties;
    }

    public AnomalyDetectionResult evaluate(
        double observedRps,
        double avgLatencyMs,
        double p95LatencyMs,
        double errorRatePercent,
        int activeRequests,
        TelemetryBaseline baseline,
        AnomalyPredictionResponse mlResponse,
        long securityRejections
    ) {
        var ap = properties.getAnomaly();

        // 1. Security check: High rate-limit rejection bursts
        if (securityRejections >= 20) {
            return AnomalyDetectionResult.anomaly(
                AnomalyCategory.SECURITY,
                securityRejections >= 50 ? AnomalySeverity.CRITICAL : AnomalySeverity.HIGH,
                AnomalyDetectionSource.RULE_BASED,
                "SECURITY_REJECTIONS",
                (double) securityRejections,
                0.0,
                100.0,
                "Excessive rate-limiting rejection burst detected (" + securityRejections + " rejected requests)",
                "RATE_LIMIT_ENFORCEMENT",
                null
            );
        }

        // 2. Severe error rate spike
        if (errorRatePercent >= ap.getErrorRateThresholdPercent()) {
            AnomalySeverity severity = errorRatePercent >= 30.0 ? AnomalySeverity.CRITICAL : AnomalySeverity.HIGH;
            double baseError = baseline.hasSufficientData() ? baseline.meanErrorRatePercent() : 0.0;
            double dev = baseError > 0 ? ((errorRatePercent - baseError) / baseError) * 100.0 : errorRatePercent;

            return AnomalyDetectionResult.anomaly(
                AnomalyCategory.BACKEND_PERFORMANCE,
                severity,
                mlResponse != null && mlResponse.isAnomaly() ? AnomalyDetectionSource.HYBRID : AnomalyDetectionSource.RULE_BASED,
                "ERROR_RATE",
                errorRatePercent,
                baseError,
                dev,
                String.format("Error rate spiked to %.1f%% (baseline: %.1f%%)", errorRatePercent, baseError),
                "CIRCUIT_BREAK",
                mlResponse != null ? mlResponse.modelVersion() : null
            );
        }

        // 3. Response latency spike
        if (avgLatencyMs >= 200.0 && baseline.hasSufficientData() && avgLatencyMs >= baseline.meanLatencyMs() * ap.getLatencySpikeMultiplier()) {
            AnomalySeverity severity = avgLatencyMs >= 1000.0 ? AnomalySeverity.CRITICAL : AnomalySeverity.HIGH;
            double dev = ((avgLatencyMs - baseline.meanLatencyMs()) / Math.max(1.0, baseline.meanLatencyMs())) * 100.0;

            return AnomalyDetectionResult.anomaly(
                AnomalyCategory.BACKEND_PERFORMANCE,
                severity,
                mlResponse != null && mlResponse.isAnomaly() ? AnomalyDetectionSource.HYBRID : AnomalyDetectionSource.RULE_BASED,
                "AVG_LATENCY",
                avgLatencyMs,
                baseline.meanLatencyMs(),
                dev,
                String.format("Response latency spiked to %.1f ms (recent baseline: %.1f ms)", avgLatencyMs, baseline.meanLatencyMs()),
                "HEALTH_RECHECK",
                mlResponse != null ? mlResponse.modelVersion() : null
            );
        }

        // 4. Traffic surge
        if (observedRps >= 15.0 && baseline.hasSufficientData() && observedRps >= baseline.meanRps() * ap.getTrafficSpikeMultiplier()) {
            AnomalySeverity severity = observedRps >= baseline.meanRps() * 4.0 ? AnomalySeverity.CRITICAL : AnomalySeverity.HIGH;
            double dev = ((observedRps - baseline.meanRps()) / Math.max(1.0, baseline.meanRps())) * 100.0;

            return AnomalyDetectionResult.anomaly(
                AnomalyCategory.TRAFFIC,
                severity,
                mlResponse != null && mlResponse.isAnomaly() ? AnomalyDetectionSource.HYBRID : AnomalyDetectionSource.RULE_BASED,
                "REQUEST_RATE",
                observedRps,
                baseline.meanRps(),
                dev,
                String.format("Sudden traffic surge to %.1f RPS (baseline: %.1f RPS)", observedRps, baseline.meanRps()),
                "SCALE_UP_NOTIFY",
                mlResponse != null ? mlResponse.modelVersion() : null
            );
        }

        // 5. Unexpected traffic drop
        if (baseline.hasSufficientData() && baseline.meanRps() >= 10.0 && observedRps <= baseline.meanRps() * ap.getTrafficDropRatio()) {
            double dev = ((observedRps - baseline.meanRps()) / baseline.meanRps()) * 100.0;
            return AnomalyDetectionResult.anomaly(
                AnomalyCategory.TRAFFIC,
                AnomalySeverity.HIGH,
                AnomalyDetectionSource.RULE_BASED,
                "TRAFFIC_DROP",
                observedRps,
                baseline.meanRps(),
                dev,
                String.format("Unexpected traffic drop to %.1f RPS from baseline of %.1f RPS", observedRps, baseline.meanRps()),
                "ADMIN_ALERT",
                null
            );
        }

        // 6. ML Model Anomaly
        if (mlResponse != null && Boolean.TRUE.equals(mlResponse.isAnomaly())) {
            AnomalySeverity severity;
            try {
                severity = AnomalySeverity.valueOf(mlResponse.severity());
            } catch (Exception e) {
                severity = AnomalySeverity.MEDIUM;
            }

            return AnomalyDetectionResult.anomaly(
                AnomalyCategory.BACKEND_PERFORMANCE,
                severity,
                AnomalyDetectionSource.ML_MODEL,
                "ISOLATION_FOREST_SCORE",
                mlResponse.anomalyScore(),
                0.0,
                0.0,
                mlResponse.explanation(),
                "HEALTH_RECHECK",
                mlResponse.modelVersion()
            );
        }

        // 7. Check if baseline data was insufficient
        if (!baseline.hasSufficientData()) {
            return AnomalyDetectionResult.insufficient();
        }

        // 8. Normal steady state
        return AnomalyDetectionResult.normal();
    }
}
