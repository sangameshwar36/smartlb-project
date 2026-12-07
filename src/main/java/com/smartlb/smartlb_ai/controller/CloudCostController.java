package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.cost.BudgetStatusResponse;
import com.smartlb.smartlb_ai.dto.cost.CostEstimateResponse;
import com.smartlb.smartlb_ai.dto.cost.TenantCostAllocationResponse;
import com.smartlb.smartlb_ai.entity.CostOptimizationRecommendation;
import com.smartlb.smartlb_ai.entity.InfrastructureBudget;
import com.smartlb.smartlb_ai.enums.BudgetScope;
import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.enums.CostAllocationMethod;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.capacity.BudgetManagementService;
import com.smartlb.smartlb_ai.service.capacity.CloudCostEstimationService;
import com.smartlb.smartlb_ai.service.capacity.CostOptimizationRecommendationService;
import com.smartlb.smartlb_ai.service.capacity.TenantCostAllocationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * REST controller for multi-cloud cost estimation, tenant cost allocation,
 * explainable optimization recommendations, and budget monitoring.
 */
@RestController
@RequestMapping("/api/v1/cost")
@RequiredArgsConstructor
public class CloudCostController {

    private final CloudCostEstimationService costEstimationService;
    private final TenantCostAllocationService costAllocationService;
    private final CostOptimizationRecommendationService recommendationService;
    private final BudgetManagementService budgetManagementService;
    private final TenantAccessValidator accessValidator;

    @GetMapping("/estimate")
    public ResponseEntity<CostEstimateResponse> estimateCost(
        @RequestParam(required = false) Long tenantId,
        @RequestParam(required = false) CloudProvider provider,
        @RequestParam(required = false) String region
    ) {
        if (tenantId != null) {
            accessValidator.verifyTenantAccess(tenantId);
        }
        return ResponseEntity.ok(costEstimationService.estimateCost(tenantId, provider, region));
    }

    @GetMapping("/allocation")
    public ResponseEntity<TenantCostAllocationResponse> getAllocation(
        @RequestParam Long tenantId,
        @RequestParam(required = false) CostAllocationMethod method,
        @RequestParam(required = false) CloudProvider provider
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(costAllocationService.calculateTenantAllocation(tenantId, method, provider));
    }

    @GetMapping("/recommendations")
    public ResponseEntity<List<CostOptimizationRecommendation>> getRecommendations(
        @RequestParam(required = false) Long tenantId,
        @RequestParam(required = false) String status
    ) {
        if (tenantId != null) {
            accessValidator.verifyTenantAccess(tenantId);
        }
        return ResponseEntity.ok(recommendationService.getRecommendations(tenantId, status));
    }

    @PostMapping("/recommendations/scan")
    public ResponseEntity<List<CostOptimizationRecommendation>> scanRecommendations(
        @RequestParam(required = false) Long tenantId
    ) {
        if (tenantId != null) {
            accessValidator.verifyTenantAccess(tenantId);
        }
        return ResponseEntity.ok(recommendationService.generateRecommendations(tenantId));
    }

    @PatchMapping("/recommendations/{uuid}/status")
    public ResponseEntity<CostOptimizationRecommendation> updateRecommendationStatus(
        @PathVariable String uuid,
        @RequestParam String status
    ) {
        return ResponseEntity.ok(recommendationService.updateRecommendationStatus(uuid, status));
    }

    @GetMapping("/budgets")
    public ResponseEntity<List<BudgetStatusResponse>> getBudgets(
        @RequestParam(required = false) Long tenantId
    ) {
        if (tenantId != null) {
            accessValidator.verifyTenantAccess(tenantId);
        }
        return ResponseEntity.ok(budgetManagementService.evaluateBudgets(tenantId));
    }

    @PostMapping("/budgets")
    public ResponseEntity<InfrastructureBudget> createBudget(
        @RequestBody Map<String, Object> body
    ) {
        Long tenantId = body.get("tenantId") != null ? Long.valueOf(body.get("tenantId").toString()) : null;
        if (tenantId == null) {
            throw new IllegalArgumentException("tenantId is required");
        }
        accessValidator.verifyTenantAccess(tenantId);

        String name = (String) body.getOrDefault("name", "Default Budget");
        BudgetScope scope = body.get("scope") != null
            ? BudgetScope.valueOf(body.get("scope").toString())
            : BudgetScope.TENANT_TOTAL;
        String scopeTargetId = (String) body.get("scopeTargetId");
        BigDecimal monthlyLimit = body.get("monthlyBudgetLimit") != null
            ? new BigDecimal(body.get("monthlyBudgetLimit").toString())
            : new BigDecimal("100.00");
        BigDecimal alertThresholdPercent = body.get("alertThresholdPercent") != null
            ? new BigDecimal(body.get("alertThresholdPercent").toString())
            : new BigDecimal("80.00");
        String channel = (String) body.getOrDefault("notificationChannel", "EMAIL");

        InfrastructureBudget created = budgetManagementService.saveBudget(
            tenantId, name, scope, scopeTargetId, monthlyLimit, alertThresholdPercent, channel
        );
        return ResponseEntity.ok(created);
    }
}

