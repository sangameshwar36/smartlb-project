package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.aiops.*;
import com.smartlb.smartlb_ai.service.aiops.AutonomousSelfHealingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST API for Autonomous Self-Healing Control Plane, Cross-Signal Root-Cause Remediations,
 * and Tenant Autonomy Policies.
 */
@RestController
@RequestMapping("/api/v1/aiops")
@RequiredArgsConstructor
@Slf4j
public class AiOpsController {

    private final AutonomousSelfHealingService selfHealingService;

    @GetMapping("/incidents")
    public ResponseEntity<List<AiOpsIncidentDto>> getIncidents(
        @RequestParam(defaultValue = "1") Long tenantId
    ) {
        return ResponseEntity.ok(selfHealingService.getIncidents(tenantId));
    }

    @PostMapping("/diagnose")
    public ResponseEntity<List<AiOpsIncidentDto>> triggerDiagnosis(
        @RequestParam(defaultValue = "1") Long tenantId
    ) {
        return ResponseEntity.ok(selfHealingService.diagnoseIncidents(tenantId));
    }

    @PostMapping("/remediate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<RemediationExecutionResult> executeRemediation(
        @RequestParam(defaultValue = "1") Long tenantId,
        @RequestBody RemediationExecutionRequest request
    ) {
        return ResponseEntity.ok(selfHealingService.executeRemediation(tenantId, request));
    }

    @GetMapping("/autonomy-policy")
    public ResponseEntity<AutonomyPolicyDto> getAutonomyPolicy(
        @RequestParam(defaultValue = "1") Long tenantId
    ) {
        return ResponseEntity.ok(selfHealingService.getAutonomyPolicy(tenantId));
    }

    @PutMapping("/autonomy-policy")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AutonomyPolicyDto> updateAutonomyPolicy(
        @RequestParam(defaultValue = "1") Long tenantId,
        @RequestBody AutonomyPolicyDto policy
    ) {
        return ResponseEntity.ok(selfHealingService.updateAutonomyPolicy(tenantId, policy));
    }

    @PostMapping("/simulate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AiOpsIncidentDto> simulateIncident(
        @RequestParam(defaultValue = "1") Long tenantId,
        @RequestBody(required = false) SimulateIncidentRequest request
    ) {
        SimulateIncidentRequest req = (request != null) ? request : SimulateIncidentRequest.builder().build();
        return ResponseEntity.ok(selfHealingService.simulateIncident(tenantId, req));
    }
}
