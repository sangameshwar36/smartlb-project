package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.gtm.TenantRegionalAnalyticsResponse;
import com.smartlb.smartlb_ai.dto.region.RegionResponse;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.region.TenantRegionalService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({"/api/v1/regions", "/api/v1/tenants/{tenantId}/regions"})
@RequiredArgsConstructor
public class TenantRegionController {

    private final TenantRegionalService tenantRegionalService;
    private final TenantAccessValidator tenantAccessValidator;

    @GetMapping
    public ResponseEntity<List<RegionResponse>> getPermittedRegions(
        @PathVariable(required = false) Long tenantId
    ) {
        Long resolvedTenantId = tenantAccessValidator.resolveTenantId(tenantId);
        return ResponseEntity.ok(tenantRegionalService.getPermittedRegionsForTenant(resolvedTenantId));
    }

    @GetMapping("/analytics")
    public ResponseEntity<TenantRegionalAnalyticsResponse> getRegionalAnalytics(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long websiteId
    ) {
        Long resolvedTenantId = tenantAccessValidator.resolveTenantId(tenantId);
        return ResponseEntity.ok(tenantRegionalService.getTenantRegionalAnalytics(resolvedTenantId, websiteId));
    }
}

