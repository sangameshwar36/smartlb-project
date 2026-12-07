package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.analytics.*;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.analytics.OperationalTimelineService;
import com.smartlb.smartlb_ai.service.analytics.PerformanceAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

/**
 * REST controller for Distributed Observability & Intelligent Performance Analytics.
 */
@RestController
@RequestMapping({"/api/v1/analytics", "/api/v1/tenants/{tenantId}/analytics"})
@RequiredArgsConstructor
public class AnalyticsController {

    private final PerformanceAnalyticsService performanceAnalyticsService;
    private final OperationalTimelineService operationalTimelineService;
    private final TenantAccessValidator tenantAccessValidator;

    @GetMapping("/overview")
    public ResponseEntity<AnalyticsOverviewResponse> getOverview(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @RequestParam(required = false) Long websiteId,
        @RequestParam(required = false, defaultValue = "60") Integer minutesBack,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant start,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant end
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(performanceAnalyticsService.getOverview(resolvedId, websiteId, minutesBack, start, end));
    }

    @GetMapping("/traffic")
    public ResponseEntity<TrafficAnalyticsResponse> getTraffic(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @RequestParam(required = false) Long websiteId,
        @RequestParam(required = false, defaultValue = "60") Integer minutesBack,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant start,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant end
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(performanceAnalyticsService.getTraffic(resolvedId, websiteId, minutesBack, start, end));
    }

    @GetMapping("/performance")
    public ResponseEntity<PerformanceAnalyticsResponse> getPerformance(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @RequestParam(required = false) Long websiteId,
        @RequestParam(required = false, defaultValue = "60") Integer minutesBack,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant start,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant end
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(performanceAnalyticsService.getPerformance(resolvedId, websiteId, minutesBack, start, end));
    }

    @GetMapping("/backends")
    public ResponseEntity<List<BackendAnalyticsResponse>> getBackends(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @RequestParam(required = false) Long websiteId,
        @RequestParam(required = false, defaultValue = "60") Integer minutesBack,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant start,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant end
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(performanceAnalyticsService.getBackends(resolvedId, websiteId, minutesBack, start, end));
    }

    @GetMapping("/infrastructure")
    public ResponseEntity<InfrastructureAnalyticsResponse> getInfrastructure(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @RequestParam(required = false) Long websiteId
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(performanceAnalyticsService.getInfrastructure(resolvedId, websiteId));
    }

    @GetMapping("/operations")
    public ResponseEntity<OperationalTimelineResponse> getOperations(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @RequestParam(required = false) Long websiteId,
        @RequestParam(required = false, defaultValue = "1440") Integer minutesBack,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant start,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant end
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(operationalTimelineService.getTimeline(resolvedId, websiteId, minutesBack, start, end));
    }
}

