package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.finops.FinOpsForecastResponse;
import com.smartlb.smartlb_ai.dto.finops.FinOpsSummaryResponse;
import com.smartlb.smartlb_ai.dto.finops.RecommendationApplyResult;
import com.smartlb.smartlb_ai.dto.finops.TenantUnitEconomics;
import com.smartlb.smartlb_ai.entity.CostOptimizationRecommendation;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.finops.CloudCostIngestionService;
import com.smartlb.smartlb_ai.service.finops.SpendAnomalyGuardrailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controller exposing real-time FinOps cloud cost telemetry, executive summaries,
 * tenant unit economics, and approval-gated idle resource pruning recommendations.
 */
@RestController
@RequestMapping("/api/v1/finops")
@RequiredArgsConstructor
@Slf4j
public class FinOpsController {

    private final CloudCostIngestionService ingestionService;
    private final SpendAnomalyGuardrailService guardrailService;
    private final TenantAccessValidator accessValidator;

    /**
     * Get platform-wide FinOps cloud cost and gross margin summary (ADMIN only).
     */
    @GetMapping("/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<FinOpsSummaryResponse> getSummary(@RequestParam(required = false) String period) {
        return ResponseEntity.ok(ingestionService.getFinOpsSummary(period));
    }

    /**
     * Get tenant unit economics breakdown.
     * ADMINs can view all tenants or specific tenants.
     * Non-ADMIN tenants may only view their own unit economics.
     */
    @GetMapping("/tenants")
    public ResponseEntity<List<TenantUnitEconomics>> getTenantEconomics(
        @RequestParam(required = false) String period,
        @RequestParam(required = false) Long tenantId
    ) {
        if (tenantId != null) {
            accessValidator.verifyTenantAccess(tenantId);
            return ResponseEntity.ok(ingestionService.getTenantUnitEconomics(period, tenantId));
        }

        if (!accessValidator.isGlobalAdmin()) {
            throw new AccessDeniedException("Only platform administrators can access cross-tenant FinOps unit economics.");
        }

        return ResponseEntity.ok(ingestionService.getTenantUnitEconomics(period, null));
    }

    /**
     * Get predictive FinOps month-end forecast (ADMIN only).
     */
    @GetMapping("/forecast")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<FinOpsForecastResponse> getForecast(@RequestParam(required = false) String period) {
        return ResponseEntity.ok(ingestionService.getForecast(period));
    }

    /**
     * List optimization and idle pruning recommendations (ADMIN only).
     */
    @GetMapping("/recommendations")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<CostOptimizationRecommendation>> getRecommendations() {
        return ResponseEntity.ok(guardrailService.scanIdleResources());
    }

    /**
     * Apply or dry-run a cost optimization recommendation with approval gates (ADMIN only).
     * Enforces dryRun = true by default.
     */
    @PostMapping("/recommendations/{uuid}/apply")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<RecommendationApplyResult> applyRecommendation(
        @PathVariable String uuid,
        @RequestParam(defaultValue = "true") boolean dryRun
    ) {
        Long adminUserId = 1L;
        try {
            adminUserId = accessValidator.getCurrentUser().getId();
        } catch (Exception ignored) {
        }
        return ResponseEntity.ok(guardrailService.applyRecommendation(uuid, dryRun, adminUserId));
    }
}
