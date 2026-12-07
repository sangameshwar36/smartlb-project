package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.ml.MlEvaluationMetricsDto;
import com.smartlb.smartlb_ai.dto.ml.MlModelDriftResponse;
import com.smartlb.smartlb_ai.dto.ml.MlModelRegistryResponse;
import com.smartlb.smartlb_ai.service.ml.ModelEvaluationService;
import com.smartlb.smartlb_ai.service.ml.WorkloadPredictionClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Controller exposing MLOps model registry inspection, Concept/Data drift metrics,
 * live Active vs. Shadow evaluation telemetry, and administrative retraining & promotion controls.
 */
@RestController
@RequestMapping("/api/v1/mlops")
@RequiredArgsConstructor
@Slf4j
public class MlOpsController {

    private final ModelEvaluationService evaluationService;
    private final WorkloadPredictionClient predictionClient;

    /**
     * Get registered models with versioning, algorithm, training window, and operational status.
     */
    @GetMapping("/models")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<MlModelRegistryResponse> getModels() {
        return ResponseEntity.ok(predictionClient.getModelRegistry().orElse(null));
    }

    /**
     * Get real-time Concept and Data Drift telemetry (MAE sliding window, PSI, drift flag).
     */
    @GetMapping("/drift")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<MlModelDriftResponse> getDrift() {
        return ResponseEntity.ok(predictionClient.getDriftStatus().orElse(null));
    }

    /**
     * Get live evaluation telemetry comparing Active vs. Shadow models (MAE/MAPE delta, sample count).
     */
    @GetMapping("/evaluation")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<MlEvaluationMetricsDto> getEvaluation() {
        return ResponseEntity.ok(evaluationService.getEvaluationMetrics());
    }

    /**
     * Ingest manual or synthetic prediction accuracy observation for model evaluation.
     */
    @PostMapping("/evaluate")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<Map<String, Object>> recordObservation(
        @RequestBody Map<String, Object> body
    ) {
        double predicted = Double.parseDouble(body.getOrDefault("predicted", "10.0").toString());
        double actual = Double.parseDouble(body.getOrDefault("actual", "10.0").toString());
        String target = body.getOrDefault("target", "ACTIVE").toString();

        if ("SHADOW".equalsIgnoreCase(target)) {
            evaluationService.recordShadowObservation(predicted, actual);
        } else {
            evaluationService.recordActiveObservation(predicted, actual);
        }

        return ResponseEntity.ok(Map.of(
            "status", "RECORDED",
            "target", target,
            "metrics", evaluationService.getEvaluationMetrics()
        ));
    }

    /**
     * Trigger online incremental retraining and register new model in SHADOW status (ADMIN only).
     */
    @PostMapping("/retrain")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> triggerRetraining(
        @RequestBody(required = false) Map<String, String> body,
        Authentication auth
    ) {
        String algorithm = body != null ? body.get("algorithm") : "OnlineAdaptiveRegressor";
        String window = body != null ? body.get("trainingWindow") : "sliding-buffer";
        String actor = auth != null ? auth.getName() : "admin@smartlb.ai";

        boolean success = evaluationService.triggerRetraining(algorithm, window, actor);
        return ResponseEntity.ok(Map.of(
            "status", success ? "RETRAINING_INITIATED" : "RETRAINING_FAILED",
            "algorithm", algorithm,
            "trainingWindow", window,
            "registeredStatus", "SHADOW"
        ));
    }

    /**
     * Manually promote candidate shadow model to ACTIVE (ADMIN only).
     */
    @PostMapping("/promote")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> promoteShadow(
        @RequestBody(required = false) Map<String, String> body,
        Authentication auth
    ) {
        String modelId = body != null ? body.get("modelId") : null;
        String actor = auth != null ? auth.getName() : "admin@smartlb.ai";

        boolean success = evaluationService.promoteShadowModel(modelId, actor);
        return ResponseEntity.ok(Map.of(
            "status", success ? "PROMOTED_TO_ACTIVE" : "PROMOTION_FAILED",
            "modelId", modelId != null ? modelId : "active",
            "promotedBy", actor
        ));
    }

    /**
     * Rollback active model to a previously retired model version (ADMIN only).
     */
    @PostMapping("/rollback")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> rollback(
        @RequestBody(required = false) Map<String, String> body,
        Authentication auth
    ) {
        String modelId = body != null ? body.get("modelId") : null;
        String actor = auth != null ? auth.getName() : "admin@smartlb.ai";

        boolean success = evaluationService.rollbackModel(modelId, actor);
        return ResponseEntity.ok(Map.of(
            "status", success ? "ROLLED_BACK_TO_ACTIVE" : "ROLLBACK_FAILED",
            "modelId", modelId != null ? modelId : "restored",
            "rolledBackBy", actor
        ));
    }
}
