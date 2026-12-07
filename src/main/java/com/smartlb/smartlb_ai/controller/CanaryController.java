package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.canary.CanaryEvaluationResponse;
import com.smartlb.smartlb_ai.service.canary.CanaryEvaluationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REST management controller for Canary deployments, traffic splitting weights,
 * and automated rollback inspection.
 */
@RestController
@RequestMapping("/api/v1/canary")
public class CanaryController {

    private final CanaryEvaluationService canaryEvaluationService;

    public CanaryController(CanaryEvaluationService canaryEvaluationService) {
        this.canaryEvaluationService = canaryEvaluationService;
    }

    @GetMapping("/status")
    public ResponseEntity<CanaryEvaluationResponse> getStatus() {
        return ResponseEntity.ok(canaryEvaluationService.getCanaryStatus());
    }

    @PostMapping("/start")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CanaryEvaluationResponse> startCanary(
            @RequestParam(defaultValue = "v1.1.0-canary") String version,
            @RequestParam(defaultValue = "5") int initialWeight
    ) {
        canaryEvaluationService.startCanary(version, initialWeight);
        return ResponseEntity.ok(canaryEvaluationService.getCanaryStatus());
    }

    @PostMapping("/promote")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CanaryEvaluationResponse> promoteCanary(
            @RequestParam int targetWeight
    ) {
        canaryEvaluationService.promoteCanary(targetWeight);
        return ResponseEntity.ok(canaryEvaluationService.getCanaryStatus());
    }

    @PostMapping("/abort")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CanaryEvaluationResponse> abortCanary(
            @RequestBody(required = false) Map<String, String> body
    ) {
        String reason = (body != null && body.containsKey("reason"))
                ? body.get("reason")
                : "Manual administrative abort";
        canaryEvaluationService.abortCanary(reason, "ADMIN_USER");
        return ResponseEntity.ok(canaryEvaluationService.getCanaryStatus());
    }

    @PostMapping("/evaluate")
    public ResponseEntity<CanaryEvaluationResponse> evaluateMetrics(
            @RequestParam double canaryErrorRate,
            @RequestParam double canaryP99LatencyMs,
            @RequestParam(defaultValue = "false") boolean circuitBreakerTripped
    ) {
        CanaryEvaluationResponse response = canaryEvaluationService.evaluateCanary(
                canaryErrorRate,
                canaryP99LatencyMs,
                circuitBreakerTripped
        );
        return ResponseEntity.ok(response);
    }
}
