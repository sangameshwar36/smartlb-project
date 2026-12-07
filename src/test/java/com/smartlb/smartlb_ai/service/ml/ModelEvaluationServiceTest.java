package com.smartlb.smartlb_ai.service.ml;

import com.smartlb.smartlb_ai.dto.ml.MlEvaluationMetricsDto;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionRequest;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionResponse;
import com.smartlb.smartlb_ai.enums.AlertSeverity;
import com.smartlb.smartlb_ai.enums.AlertType;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.service.alert.AlertingService;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Phase 7.1 — Model Evaluation, Non-Blocking Shadow Routing & Auto-Promotion Tests")
class ModelEvaluationServiceTest {

    @Mock private WorkloadPredictionClient predictionClient;
    @Mock private AuditLoggingService auditLoggingService;
    @Mock private AlertingService alertingService;

    private ModelEvaluationService evaluationService;

    @BeforeEach
    void setUp() {
        evaluationService = new ModelEvaluationService(predictionClient, auditLoggingService, alertingService);
    }

    @Test
    @DisplayName("Should compute accurate MAE and MAPE for active and shadow observations")
    void testComputeAccuracyMetrics() {
        // Active model observations: errors = |10 - 12| = 2.0, |10 - 14| = 4.0 -> MAE = 3.0
        evaluationService.recordActiveObservation(10.0, 12.0);
        evaluationService.recordActiveObservation(10.0, 14.0);

        // Shadow model observations: errors = |10 - 11| = 1.0, |10 - 11| = 1.0 -> MAE = 1.0
        evaluationService.recordShadowObservation(10.0, 11.0);
        evaluationService.recordShadowObservation(10.0, 11.0);

        MlEvaluationMetricsDto metrics = evaluationService.getEvaluationMetrics();
        assertThat(metrics.getActiveSampleCount()).isEqualTo(2);
        assertThat(metrics.getShadowSampleCount()).isEqualTo(2);
        assertThat(metrics.getActiveMae()).isEqualTo(3.0);
        assertThat(metrics.getShadowMae()).isEqualTo(1.0);
        assertThat(metrics.getMaeDeltaPercent()).isGreaterThan(50.0);
        assertThat(metrics.isShadowEligibleForPromotion()).isFalse(); // Not yet 20 samples
    }

    @Test
    @DisplayName("Should automatically promote shadow model when >= 20 samples and >= 10% lower MAE with immutable audit log")
    void testAutoPromotionCriteriaAndAuditLogging() {
        when(predictionClient.promoteModel(anyString())).thenReturn(true);

        // Ingest 25 samples where Active MAE = 3.0 and Shadow MAE = 1.5 (50% better)
        for (int i = 0; i < 25; i++) {
            evaluationService.recordActiveObservation(10.0, 13.0);
            evaluationService.recordShadowObservation(10.0, 11.5);
        }

        MlEvaluationMetricsDto metrics = evaluationService.getEvaluationMetrics();
        assertThat(metrics.isAutoPromoted()).isTrue();
        assertThat(metrics.getActiveModelVersion()).isEqualTo("v2-rf-ensemble");

        // Verify immutable audit log was emitted
        verify(auditLoggingService, atLeastOnce()).logEvent(
            eq(AuditCategory.DEPLOYMENT),
            eq("ML_MODEL_AUTO_PROMOTED"),
            eq("system-mlops-evaluator"),
            eq("SYSTEM"),
            isNull(),
            isNull(),
            eq("ML_MODEL"),
            eq("v2-rf-ensemble"),
            eq(AuditStatus.SUCCESS),
            anyMap(),
            eq("127.0.0.1"),
            isNull()
        );
    }

    @Test
    @DisplayName("Should mirror prediction features asynchronously without blocking caller")
    void testAsynchronousShadowMirroring() throws Exception {
        WorkloadPredictionRequest request = WorkloadPredictionRequest.builder()
            .tenantId(1L)
            .websiteId(10L)
            .recentRequestRates(List.of(10.0, 12.0, 14.0, 16.0, 18.0))
            .build();

        WorkloadPredictionResponse shadowResponse = WorkloadPredictionResponse.builder()
            .tenantId(1L)
            .websiteId(10L)
            .predictedRequestRate(18.5)
            .modelVersion("v2-rf-ensemble")
            .build();

        when(predictionClient.predictWorkloadShadow(request)).thenReturn(Optional.of(shadowResponse));

        CompletableFuture<Void> future = evaluationService.mirrorShadowEvaluationAsync(request, 18.0);
        future.get(2, TimeUnit.SECONDS);

        MlEvaluationMetricsDto metrics = evaluationService.getEvaluationMetrics();
        assertThat(metrics.getShadowSampleCount()).isEqualTo(1);
        assertThat(metrics.getShadowMae()).isEqualTo(0.5);
    }

    @Test
    @DisplayName("Should trigger Concept Drift alert when active MAE exceeds threshold (3.5)")
    void testDriftAlertGeneration() {
        // Ingest 5 observations with massive error (|10 - 20| = 10.0 > 3.5)
        for (int i = 0; i < 5; i++) {
            evaluationService.recordActiveObservation(10.0, 20.0);
        }

        MlEvaluationMetricsDto metrics = evaluationService.getEvaluationMetrics();
        assertThat(metrics.isDriftDetected()).isTrue();

        verify(alertingService, atLeastOnce()).createOrDeduplicateAlert(
            eq(1L),
            isNull(),
            eq(AlertType.ML_MODEL_DRIFT),
            eq(AlertSeverity.WARNING),
            contains("Concept Drift"),
            anyString(),
            contains("ml-drift")
        );
    }

    @Test
    @DisplayName("Should safely handle offline ML client without throwing exceptions")
    void testOfflineClientFallbackSafety() {
        when(predictionClient.predictWorkloadShadow(any())).thenReturn(Optional.empty());

        WorkloadPredictionRequest request = WorkloadPredictionRequest.builder()
            .tenantId(1L)
            .websiteId(10L)
            .recentRequestRates(List.of(5.0))
            .build();

        // Must complete safely without error
        CompletableFuture<Void> future = evaluationService.mirrorShadowEvaluationAsync(request, 5.0);
        assertThat(future).isCompleted();

        MlEvaluationMetricsDto metrics = evaluationService.getEvaluationMetrics();
        assertThat(metrics.getShadowSampleCount()).isEqualTo(0);
    }
}
