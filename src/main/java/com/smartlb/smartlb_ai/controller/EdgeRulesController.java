package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.edgerule.*;
import com.smartlb.smartlb_ai.service.security.EdgeRuleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controller exposing programmable L7 edge rules management, dry-run simulation,
 * and bot detection telemetry with strict tenant isolation.
 */
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/websites/{websiteId}/edge-rules")
@RequiredArgsConstructor
@Slf4j
public class EdgeRulesController {

    private final EdgeRuleService edgeRuleService;

    /**
     * Get all edge rules for a website, ordered by priority.
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('USER', 'CUSTOMER', 'ADMIN')")
    public ResponseEntity<List<EdgeRuleResponse>> getRules(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        return ResponseEntity.ok(edgeRuleService.getRules(tenantId, websiteId));
    }

    /**
     * Create a new edge rule.
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<EdgeRuleResponse> createRule(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @RequestBody EdgeRuleRequest request,
        Authentication auth
    ) {
        String actor = auth != null ? auth.getName() : "admin@smartlb.ai";
        EdgeRuleResponse response = edgeRuleService.createRule(tenantId, websiteId, request, actor);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Update an existing edge rule.
     */
    @PutMapping("/{ruleId}")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<EdgeRuleResponse> updateRule(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long ruleId,
        @RequestBody EdgeRuleRequest request,
        Authentication auth
    ) {
        String actor = auth != null ? auth.getName() : "admin@smartlb.ai";
        EdgeRuleResponse response = edgeRuleService.updateRule(tenantId, websiteId, ruleId, request, actor);
        return ResponseEntity.ok(response);
    }

    /**
     * Delete an edge rule.
     */
    @DeleteMapping("/{ruleId}")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<Void> deleteRule(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long ruleId,
        Authentication auth
    ) {
        String actor = auth != null ? auth.getName() : "admin@smartlb.ai";
        edgeRuleService.deleteRule(tenantId, websiteId, ruleId, actor);
        return ResponseEntity.noContent().build();
    }

    /**
     * Toggle edge rule enabled/disabled status.
     */
    @PatchMapping("/{ruleId}/toggle")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<EdgeRuleResponse> toggleRule(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long ruleId,
        Authentication auth
    ) {
        String actor = auth != null ? auth.getName() : "admin@smartlb.ai";
        EdgeRuleResponse response = edgeRuleService.toggleRule(tenantId, websiteId, ruleId, actor);
        return ResponseEntity.ok(response);
    }

    /**
     * Dry-run simulation: test an arbitrary request against active rules & bot scoring.
     */
    @PostMapping("/test-evaluate")
    @PreAuthorize("hasAnyRole('USER', 'CUSTOMER', 'ADMIN')")
    public ResponseEntity<DryRunSimulationResponse> simulate(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @RequestBody DryRunSimulationRequest request
    ) {
        return ResponseEntity.ok(edgeRuleService.simulateDryRun(websiteId, request));
    }

    /**
     * Get live bot detection and mitigation telemetry.
     */
    @GetMapping("/bot-stats")
    @PreAuthorize("hasAnyRole('USER', 'CUSTOMER', 'ADMIN')")
    public ResponseEntity<BotStatsResponse> getBotStats(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        return ResponseEntity.ok(edgeRuleService.getBotStats(tenantId, websiteId));
    }
}
