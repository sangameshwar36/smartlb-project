package com.smartlb.smartlb_ai.service.anomaly;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.ml.AnomalyPredictionResponse;
import com.smartlb.smartlb_ai.enums.AnomalyCategory;
import com.smartlb.smartlb_ai.enums.AnomalySeverity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AnomalyScoringEngineTest {

    private AnomalyScoringEngine engine;
    private TelemetryBaseline baseline;

    @BeforeEach
    void setUp() {
        SmartLbProperties properties = new SmartLbProperties();
        properties.getAnomaly().setEnabled(true);
        properties.getAnomaly().setTrafficSpikeMultiplier(2.0);
        properties.getAnomaly().setTrafficDropRatio(0.2);
        properties.getAnomaly().setLatencySpikeMultiplier(2.5);
        properties.getAnomaly().setErrorRateThresholdPercent(15.0);

        engine = new AnomalyScoringEngine(properties);
        // Established baseline: 100 RPS mean, 10 std; 50ms latency mean, 5 std; 1% error rate
        baseline = new TelemetryBaseline(100.0, 10.0, 50.0, 5.0, 1.0, 10, true);
    }

    @Test
    void steadyTraffic_returnsNormalResult() {
        AnomalyDetectionResult result = engine.evaluate(
            105.0, 52.0, 55.0, 1.2, 5, baseline, null, 0
        );

        assertThat(result.isAnomaly()).isFalse();
        assertThat(result.insufficientData()).isFalse();
    }

    @Test
    void trafficSpike_detectsTrafficAnomaly() {
        // 250 RPS is well above 100 * 2.0 = 200 threshold
        AnomalyDetectionResult result = engine.evaluate(
            250.0, 50.0, 55.0, 1.0, 10, baseline, null, 0
        );

        assertThat(result.isAnomaly()).isTrue();
        assertThat(result.category()).isEqualTo(AnomalyCategory.TRAFFIC);
        assertThat(result.severity()).isEqualTo(AnomalySeverity.HIGH);
        assertThat(result.metricName()).isEqualTo("REQUEST_RATE");
        assertThat(result.observedValue()).isEqualTo(250.0);
    }

    @Test
    void trafficDrop_detectsTrafficAnomaly() {
        // 10 RPS is well below 100 * 0.2 = 20 threshold
        AnomalyDetectionResult result = engine.evaluate(
            10.0, 50.0, 55.0, 1.0, 1, baseline, null, 0
        );

        assertThat(result.isAnomaly()).isTrue();
        assertThat(result.category()).isEqualTo(AnomalyCategory.TRAFFIC);
        assertThat(result.severity()).isEqualTo(AnomalySeverity.HIGH);
        assertThat(result.metricName()).isEqualTo("TRAFFIC_DROP");
    }

    @Test
    void latencySpike_detectsPerformanceAnomaly() {
        // 200ms latency is 4x baseline mean 50ms
        AnomalyDetectionResult result = engine.evaluate(
            100.0, 200.0, 250.0, 1.0, 5, baseline, null, 0
        );

        assertThat(result.isAnomaly()).isTrue();
        assertThat(result.category()).isEqualTo(AnomalyCategory.BACKEND_PERFORMANCE);
        assertThat(result.severity()).isEqualTo(AnomalySeverity.HIGH);
        assertThat(result.metricName()).isEqualTo("AVG_LATENCY");
    }

    @Test
    void errorRateSpike_detectsCriticalPerformanceAnomaly() {
        // 35% error rate is > 15% threshold and > 25% (CRITICAL)
        AnomalyDetectionResult result = engine.evaluate(
            100.0, 50.0, 55.0, 35.0, 5, baseline, null, 0
        );

        assertThat(result.isAnomaly()).isTrue();
        assertThat(result.category()).isEqualTo(AnomalyCategory.BACKEND_PERFORMANCE);
        assertThat(result.severity()).isEqualTo(AnomalySeverity.CRITICAL);
        assertThat(result.metricName()).isEqualTo("ERROR_RATE");
    }

    @Test
    void rateLimitRejections_detectsSecurityAnomaly() {
        AnomalyDetectionResult result = engine.evaluate(
            100.0, 50.0, 55.0, 1.0, 5, baseline, null, 25
        );

        assertThat(result.isAnomaly()).isTrue();
        assertThat(result.category()).isEqualTo(AnomalyCategory.SECURITY);
        assertThat(result.severity()).isEqualTo(AnomalySeverity.HIGH);
        assertThat(result.metricName()).isEqualTo("SECURITY_REJECTIONS");
    }

    @Test
    void insufficientBaselineData_returnsInsufficientDataResult() {
        TelemetryBaseline emptyBaseline = TelemetryBaseline.insufficient();

        AnomalyDetectionResult result = engine.evaluate(
            50.0, 40.0, 45.0, 0.5, 2, emptyBaseline, null, 0
        );

        assertThat(result.isAnomaly()).isFalse();
        assertThat(result.insufficientData()).isTrue();
    }

    @Test
    void mlModelAnomaly_integratesMLPrediction() {
        AnomalyPredictionResponse mlResponse = new AnomalyPredictionResponse(
            true, -0.35, "HIGH", 0.95, "Unsupervised outlier detected", "isolation-forest-1.0.0"
        );

        AnomalyDetectionResult result = engine.evaluate(
            100.0, 50.0, 55.0, 1.0, 5, baseline, mlResponse, 0
        );

        assertThat(result.isAnomaly()).isTrue();
        assertThat(result.detectionSource()).isEqualTo(com.smartlb.smartlb_ai.enums.AnomalyDetectionSource.ML_MODEL);
        assertThat(result.modelVersion()).isEqualTo("isolation-forest-1.0.0");
    }
}
