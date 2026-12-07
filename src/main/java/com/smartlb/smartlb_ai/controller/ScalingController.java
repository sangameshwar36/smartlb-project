package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.scaling.*;
import com.smartlb.smartlb_ai.service.scaling.ScalingPolicyService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for auto-scaling policy management, status inspection,
 * and operation auditing.
 */
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/websites/{websiteId}/scaling")
public class ScalingController {

    private final ScalingPolicyService scalingPolicyService;

    public ScalingController(ScalingPolicyService scalingPolicyService) {
        this.scalingPolicyService = scalingPolicyService;
    }

    @GetMapping
    public ResponseEntity<ScalingPolicyResponse> getPolicy(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        return ResponseEntity.ok(scalingPolicyService.getPolicy(tenantId, websiteId));
    }

    @PutMapping
    public ResponseEntity<ScalingPolicyResponse> updatePolicy(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @Valid @RequestBody ScalingPolicyRequest request
    ) {
        return ResponseEntity.ok(scalingPolicyService.updatePolicy(tenantId, websiteId, request));
    }

    @GetMapping("/status")
    public ResponseEntity<ScalingStatusResponse> getStatus(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        return ResponseEntity.ok(scalingPolicyService.getStatus(tenantId, websiteId));
    }

    @GetMapping("/history")
    public ResponseEntity<PageResponse<ScalingEventResponse>> getHistory(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(scalingPolicyService.getHistory(tenantId, websiteId, pageable));
    }

    @PostMapping("/evaluate")
    public ResponseEntity<ScalingExecutionResult> triggerEvaluation(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        return ResponseEntity.ok(scalingPolicyService.triggerEvaluation(tenantId, websiteId));
    }
}
