package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.availability.AvailabilityHistoryPoint;
import com.smartlb.smartlb_ai.dto.availability.AvailabilitySummaryResponse;
import com.smartlb.smartlb_ai.enums.PeriodType;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.availability.AvailabilityCalculationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for multi-tier availability and uptime analytics.
 */
@RestController
@RequestMapping({"/api/v1/availability", "/api/v1/tenants/{tenantId}/availability"})
@RequiredArgsConstructor
public class AvailabilityController {

    private final AvailabilityCalculationService availabilityCalculationService;
    private final TenantAccessValidator tenantAccessValidator;

    @GetMapping
    public ResponseEntity<AvailabilitySummaryResponse> getSummary(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @RequestParam(required = false) Long websiteId
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(availabilityCalculationService.getAvailabilitySummary(resolvedId, websiteId));
    }

    @GetMapping("/history")
    public ResponseEntity<List<AvailabilityHistoryPoint>> getHistory(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @RequestParam(required = false) Long websiteId,
        @RequestParam(required = false, defaultValue = "DAILY") PeriodType periodType,
        @RequestParam(required = false, defaultValue = "14") Integer limit
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(availabilityCalculationService.getAvailabilityHistory(resolvedId, websiteId, periodType, limit != null ? limit : 14));
    }
}

