package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.developer.ApiUsageLogResponse;
import com.smartlb.smartlb_ai.dto.developer.DeveloperAnalyticsResponse;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.developer.DeveloperAnalyticsService;
import com.smartlb.smartlb_ai.service.developer.OpenApiDocumentationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/developer")
@RequiredArgsConstructor
@Slf4j
public class DeveloperPortalController {

    private final DeveloperAnalyticsService analyticsService;
    private final OpenApiDocumentationService openApiDocumentationService;
    private final TenantAccessValidator accessValidator;

    @GetMapping("/analytics")
    public ResponseEntity<DeveloperAnalyticsResponse> getDeveloperAnalytics(
        @PathVariable Long tenantId,
        @RequestParam(defaultValue = "7") int days
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(analyticsService.getAnalytics(tenantId, days));
    }

    @GetMapping("/usage-logs")
    public ResponseEntity<Page<ApiUsageLogResponse>> getUsageLogs(
        @PathVariable Long tenantId,
        @PageableDefault(size = 20, sort = "timestamp", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(analyticsService.getUsageLogs(tenantId, pageable));
    }

    @GetMapping("/openapi.json")
    public ResponseEntity<Map<String, Object>> getOpenApiSpec(@PathVariable Long tenantId) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(openApiDocumentationService.getOpenApiSpec());
    }
}

