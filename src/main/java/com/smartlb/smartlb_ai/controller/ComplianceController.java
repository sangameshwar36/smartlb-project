package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.compliance.*;
import com.smartlb.smartlb_ai.service.compliance.ContinuousComplianceService;
import com.smartlb.smartlb_ai.service.compliance.PolicyAsCodeEngine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/compliance")
@RequiredArgsConstructor
@Slf4j
public class ComplianceController {

    private final ContinuousComplianceService complianceService;
    private final PolicyAsCodeEngine policyAsCodeEngine;

    @GetMapping("/posture")
    public ResponseEntity<CompliancePostureSummaryDto> getPostureSummary(@PathVariable Long tenantId) {
        return ResponseEntity.ok(complianceService.getPostureSummary(tenantId));
    }

    @GetMapping("/controls")
    public ResponseEntity<List<ComplianceControlDto>> getControls(@PathVariable Long tenantId) {
        return ResponseEntity.ok(complianceService.evaluateControls(tenantId));
    }

    @PostMapping("/evidence-bundle")
    public ResponseEntity<ComplianceEvidenceBundleDto> exportEvidenceBundle(@PathVariable Long tenantId) {
        return ResponseEntity.ok(complianceService.generateEvidenceBundle(tenantId));
    }

    @PostMapping("/policy-evaluate")
    public ResponseEntity<PolicyEvaluationResult> evaluatePolicy(
        @PathVariable Long tenantId,
        @RequestBody PolicyEvaluationRequest request
    ) {
        return ResponseEntity.ok(policyAsCodeEngine.evaluate(request));
    }

    @GetMapping("/guardrails")
    public ResponseEntity<Map<String, Boolean>> getGuardrails(@PathVariable Long tenantId) {
        return ResponseEntity.ok(Map.of(
            "strictPciMode", policyAsCodeEngine.isStrictPciMode(tenantId),
            "requireRateLimitRule", policyAsCodeEngine.isRequireRateLimit(tenantId)
        ));
    }

    @PostMapping("/guardrails")
    public ResponseEntity<Map<String, Boolean>> updateGuardrails(
        @PathVariable Long tenantId,
        @RequestBody Map<String, Boolean> toggles
    ) {
        if (toggles.containsKey("strictPciMode")) {
            policyAsCodeEngine.setStrictPciMode(tenantId, Boolean.TRUE.equals(toggles.get("strictPciMode")));
        }
        if (toggles.containsKey("requireRateLimitRule")) {
            policyAsCodeEngine.setRequireRateLimit(tenantId, Boolean.TRUE.equals(toggles.get("requireRateLimitRule")));
        }
        return ResponseEntity.ok(Map.of(
            "strictPciMode", policyAsCodeEngine.isStrictPciMode(tenantId),
            "requireRateLimitRule", policyAsCodeEngine.isRequireRateLimit(tenantId)
        ));
    }
}
