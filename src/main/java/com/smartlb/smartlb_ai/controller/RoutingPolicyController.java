package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.RoutingPolicyResponse;
import com.smartlb.smartlb_ai.dto.UpdateRoutingPolicyRequest;
import com.smartlb.smartlb_ai.dto.UpdateRoutingPolicyStatusRequest;
import com.smartlb.smartlb_ai.service.RoutingPolicyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for configuring routing policies for websites.
 */
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/websites/{websiteId}/routing-policy")
@RequiredArgsConstructor
public class RoutingPolicyController {

    private final RoutingPolicyService routingPolicyService;

    @GetMapping
    public ResponseEntity<RoutingPolicyResponse> getRoutingPolicy(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        return ResponseEntity.ok(routingPolicyService.getRoutingPolicy(tenantId, websiteId));
    }

    @PutMapping
    public ResponseEntity<RoutingPolicyResponse> createOrUpdatePolicy(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @Valid @RequestBody UpdateRoutingPolicyRequest request
    ) {
        return ResponseEntity.ok(routingPolicyService.createOrUpdatePolicy(tenantId, websiteId, request));
    }

    @PatchMapping("/status")
    public ResponseEntity<RoutingPolicyResponse> updatePolicyStatus(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @Valid @RequestBody UpdateRoutingPolicyStatusRequest request
    ) {
        return ResponseEntity.ok(routingPolicyService.updatePolicyStatus(tenantId, websiteId, request));
    }
}
