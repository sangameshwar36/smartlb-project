package com.smartlb.smartlb_ai.service.ml;

import com.smartlb.smartlb_ai.dto.ml.MlEvaluationMetricsDto;
import com.smartlb.smartlb_ai.dto.ml.MlModelDriftResponse;
import com.smartlb.smartlb_ai.dto.ml.MlModelMetadataDto;
import com.smartlb.smartlb_ai.dto.ml.MlModelRegistryResponse;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionRequest;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionResponse;
import com.smartlb.smartlb_ai.enums.AlertSeverity;
import com.smartlb.smartlb_ai.enums.AlertType;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.service.alert.AlertingService;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Service managing live Active vs. Shadow ML model evaluation,
 * asynchronous non-blocking prediction mirroring, Concept/Data drift alerting,
 * and immutable audit-logged auto-promotion.
 */
@Service
@Slf4j
public class ModelEvaluationService {

    private final WorkloadPredictionClient predictionClient;
    private final AuditLoggingService auditLoggingService;
    private final AlertingService alertingService;

    // Dedicated bounded daemon thread pool for non-blocking shadow evaluation
    private final ExecutorService shadowExecutor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "ml-shadow-evaluator");
        t.setDaemon(true);
        return t;
    });

    private final Deque<PredictionPair> activeObservations = new ArrayDeque<>();
    private final Deque<PredictionPair> shadowObservations = new ArrayDeque<>();
    private final Object observationLock = new Object();

    private static final int MAX_SLIDING_WINDOW = 100;
    private static final int MIN_SAMPLES_FOR_PROMOTION = 20;
    private static final double PROMOTION_MAE_DELTA_THRESHOLD_PCT = 10.0;
    private static final double DRIFT_MAE_THRESHOLD = 3.5;

    private String activeModelVersion = "v1-arima-baseline";
    private String shadowModelVersion = "v2-rf-ensemble";
    private final AtomicBoolean autoPromoted = new AtomicBoolean(false);

    public record PredictionPair(double predicted, double actual, Instant recordedAt) {}

    public ModelEvaluationService(
        WorkloadPredictionClient predictionClient,
        @Autowired(required = false) AuditLoggingService auditLoggingService,
        @Autowired(required = false) AlertingService alertingService
    ) {
        this.predictionClient = predictionClient;
        this.auditLoggingService = auditLoggingService;
        this.alertingService = alertingService;
    }

    /**
     * Record live prediction accuracy observation for the ACTIVE model.
     */
    public void recordActiveObservation(double predicted, double actual) {
        synchronized (observationLock) {
            if (activeObservations.size() >= MAX_SLIDING_WINDOW) {
                activeObservations.pollFirst();
            }
            activeObservations.addLast(new PredictionPair(predicted, actual, Instant.now()));
        }

        // Fire-and-forget sync to ML service drift telemetry
        CompletableFuture.runAsync(() -> predictionClient.recordTelemetry(predicted, actual), shadowExecutor);

        // Check for concept drift on active model
        checkDriftConditions();
    }

    /**
     * Record prediction accuracy observation for the candidate SHADOW model.
     */
    public void recordShadowObservation(double predicted, double actual) {
        synchronized (observationLock) {
            if (shadowObservations.size() >= MAX_SLIDING_WINDOW) {
                shadowObservations.pollFirst();
            }
            shadowObservations.addLast(new PredictionPair(predicted, actual, Instant.now()));
        }

        // Check if shadow model meets automated promotion criteria
        evaluateAutoPromotion();
    }

    /**
     * Non-blocking asynchronous shadow evaluation mirror.
     * Mirrors prediction features to shadow model and evaluates accuracy without
     * impacting live reverse proxy latency.
     */
    public CompletableFuture<Void> mirrorShadowEvaluationAsync(WorkloadPredictionRequest request, double actualObserved) {
        if (request == null) {
            return CompletableFuture.completedFuture(null);
        }

        return CompletableFuture.runAsync(() -> {
            try {
                Optional<WorkloadPredictionResponse> shadowPredOpt = predictionClient.predictWorkloadShadow(request);
                if (shadowPredOpt.isPresent()) {
                    WorkloadPredictionResponse shadowPred = shadowPredOpt.get();
                    recordShadowObservation(shadowPred.getPredictedRequestRate(), actualObserved);
                }
            } catch (Exception e) {
                log.debug("Shadow evaluation mirror failed or timed out: {}", e.getMessage());
            }
        }, shadowExecutor);
    }

    /**
     * Compute real-time evaluation metrics comparing Active vs. Shadow models.
     */
    public MlEvaluationMetricsDto getEvaluationMetrics() {
        synchronized (observationLock) {
            double activeMae = computeMae(activeObservations);
            double shadowMae = computeMae(shadowObservations);
            double activeMape = computeMape(activeObservations);
            double shadowMape = computeMape(shadowObservations);

            int activeCount = activeObservations.size();
            int shadowCount = shadowObservations.size();

            double maeDeltaPercent = 0.0;
            if (activeMae > 0.001) {
                maeDeltaPercent = ((activeMae - shadowMae) / activeMae) * 100.0;
            }

            boolean eligible = shadowCount >= MIN_SAMPLES_FOR_PROMOTION
                && maeDeltaPercent >= PROMOTION_MAE_DELTA_THRESHOLD_PCT;

            boolean drift = activeMae >= DRIFT_MAE_THRESHOLD;

            return MlEvaluationMetricsDto.builder()
                .activeModelVersion(activeModelVersion)
                .shadowModelVersion(shadowModelVersion)
                .activeSampleCount(activeCount)
                .shadowSampleCount(shadowCount)
                .activeMae(round(activeMae, 4))
                .shadowMae(round(shadowMae, 4))
                .activeMape(round(activeMape, 2))
                .shadowMape(round(shadowMape, 2))
                .maeDeltaPercent(round(maeDeltaPercent, 2))
                .autoPromoted(autoPromoted.get())
                .driftDetected(drift)
                .shadowEligibleForPromotion(eligible)
                .build();
        }
    }

    /**
     * Evaluate automated promotion criteria:
     * Promote SHADOW -> ACTIVE only when:
     * 1. Shadow has >= 20 samples
     * 2. Shadow MAE is >= 10% lower than Active MAE
     * 3. Emits immutable audit log via AuditLoggingService
     */
    public synchronized boolean evaluateAutoPromotion() {
        if (autoPromoted.get()) {
            return false;
        }

        MlEvaluationMetricsDto metrics = getEvaluationMetrics();
        if (metrics.isShadowEligibleForPromotion()) {
            log.info("Auto-promotion criteria met: Shadow model {} has {}% lower MAE ({}) than Active model {} ({}) across {} samples",
                metrics.getShadowModelVersion(), metrics.getMaeDeltaPercent(), metrics.getShadowMae(),
                metrics.getActiveModelVersion(), metrics.getActiveMae(), metrics.getShadowSampleCount());

            boolean promoted = predictionClient.promoteModel(metrics.getShadowModelVersion());
            if (promoted) {
                String previousActive = activeModelVersion;
                activeModelVersion = metrics.getShadowModelVersion();
                shadowModelVersion = "none";
                autoPromoted.set(true);

                // Immutable Audit Event
                if (auditLoggingService != null) {
                    Map<String, Object> metadata = new HashMap<>();
                    metadata.put("previousActiveModel", previousActive);
                    metadata.put("promotedModel", activeModelVersion);
                    metadata.put("maeDeltaPercent", metrics.getMaeDeltaPercent());
                    metadata.put("activeMae", metrics.getActiveMae());
                    metadata.put("shadowMae", metrics.getShadowMae());
                    metadata.put("sampleCount", metrics.getShadowSampleCount());
                    metadata.put("promotionType", "AUTOMATED_SHADOW_EVALUATION");

                    auditLoggingService.logEvent(
                        AuditCategory.DEPLOYMENT,
                        "ML_MODEL_AUTO_PROMOTED",
                        "system-mlops-evaluator",
                        "SYSTEM",
                        null,
                        null,
                        "ML_MODEL",
                        activeModelVersion,
                        AuditStatus.SUCCESS,
                        metadata,
                        "127.0.0.1",
                        null
                    );
                }
                return true;
            }
        }
        return false;
    }

    /**
     * Manually promote a shadow model by administrator.
     */
    public boolean promoteShadowModel(String modelId, String actorEmail) {
        String targetModel = modelId != null ? modelId : shadowModelVersion;
        boolean promoted = predictionClient.promoteModel(targetModel);
        if (promoted) {
            String prevActive = activeModelVersion;
            activeModelVersion = targetModel;
            shadowModelVersion = "none";

            if (auditLoggingService != null) {
                Map<String, Object> metadata = Map.of(
                    "previousActiveModel", prevActive,
                    "promotedModel", targetModel,
                    "promotedBy", actorEmail != null ? actorEmail : "admin@smartlb.ai",
                    "promotionType", "MANUAL_ADMIN_PROMOTION"
                );
                auditLoggingService.logEvent(
                    AuditCategory.DEPLOYMENT,
                    "ML_MODEL_MANUALLY_PROMOTED",
                    actorEmail != null ? actorEmail : "admin@smartlb.ai",
                    "ADMIN",
                    null,
                    null,
                    "ML_MODEL",
                    targetModel,
                    AuditStatus.SUCCESS,
                    metadata,
                    "127.0.0.1",
                    null
                );
            }
            return true;
        }
        return false;
    }

    /**
     * Rollback to a previously retired model version.
     */
    public boolean rollbackModel(String modelId, String actorEmail) {
        boolean rolledBack = predictionClient.rollbackModel(modelId);
        if (rolledBack) {
            String prevActive = activeModelVersion;
            activeModelVersion = modelId != null ? modelId : "v1-arima-baseline";

            if (auditLoggingService != null) {
                Map<String, Object> metadata = Map.of(
                    "previousActiveModel", prevActive,
                    "restoredModel", activeModelVersion,
                    "rolledBackBy", actorEmail != null ? actorEmail : "admin@smartlb.ai"
                );
                auditLoggingService.logEvent(
                    AuditCategory.DEPLOYMENT,
                    "ML_MODEL_ROLLBACK_EXECUTED",
                    actorEmail != null ? actorEmail : "admin@smartlb.ai",
                    "ADMIN",
                    null,
                    null,
                    "ML_MODEL",
                    activeModelVersion,
                    AuditStatus.SUCCESS,
                    metadata,
                    "127.0.0.1",
                    null
                );
            }
            return true;
        }
        return false;
    }

    /**
     * Trigger online incremental retraining and register in SHADOW state.
     */
    public boolean triggerRetraining(String algorithm, String trainingWindow, String actorEmail) {
        boolean retrained = predictionClient.retrainModel(algorithm, trainingWindow);
        if (retrained) {
            shadowModelVersion = "v-online-retrained";
            autoPromoted.set(false);

            if (auditLoggingService != null) {
                Map<String, Object> metadata = Map.of(
                    "algorithm", algorithm != null ? algorithm : "OnlineAdaptiveRegressor",
                    "trainingWindow", trainingWindow != null ? trainingWindow : "sliding-buffer",
                    "triggeredBy", actorEmail != null ? actorEmail : "admin@smartlb.ai"
                );
                auditLoggingService.logEvent(
                    AuditCategory.CONFIGURATION,
                    "ML_MODEL_RETRAIN_TRIGGERED",
                    actorEmail != null ? actorEmail : "admin@smartlb.ai",
                    "ADMIN",
                    null,
                    null,
                    "ML_MODEL",
                    "v-online-retrained",
                    AuditStatus.SUCCESS,
                    metadata,
                    "127.0.0.1",
                    null
                );
            }
            return true;
        }
        return false;
    }

    private void checkDriftConditions() {
        double currentMae = 0.0;
        synchronized (observationLock) {
            currentMae = computeMae(activeObservations);
        }

        if (currentMae >= DRIFT_MAE_THRESHOLD) {
            if (alertingService != null) {
                alertingService.createOrDeduplicateAlert(
                    1L,
                    null,
                    AlertType.ML_MODEL_DRIFT,
                    AlertSeverity.WARNING,
                    "ML Workload Model Concept Drift Detected",
                    String.format("Active model %s observed MAE (%.2f) exceeded threshold (%.2f). Retraining recommended.",
                        activeModelVersion, currentMae, DRIFT_MAE_THRESHOLD),
                    "ml-drift-" + activeModelVersion
                );
            }
        }
    }

    private double computeMae(Deque<PredictionPair> pairs) {
        if (pairs.isEmpty()) return 0.0;
        double sum = 0.0;
        for (PredictionPair p : pairs) {
            sum += Math.abs(p.predicted() - p.actual());
        }
        return sum / pairs.size();
    }

    private double computeMape(Deque<PredictionPair> pairs) {
        if (pairs.isEmpty()) return 0.0;
        double sum = 0.0;
        for (PredictionPair p : pairs) {
            sum += (Math.abs(p.predicted() - p.actual()) / Math.max(1.0, p.actual())) * 100.0;
        }
        return sum / pairs.size();
    }

    private double round(double val, int places) {
        double scale = Math.pow(10, places);
        return Math.round(val * scale) / scale;
    }

    public void setActiveModelVersion(String version) {
        this.activeModelVersion = version;
    }

    public void setShadowModelVersion(String version) {
        this.shadowModelVersion = version;
    }

    public void resetAutoPromotedFlag() {
        this.autoPromoted.set(false);
    }
}
