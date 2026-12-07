package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.analytics.OperationalTimelineResponse;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.analytics.OperationalTimelineService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

/**
 * REST controller for unified multi-source operational event timelines.
 */
@RestController
@RequestMapping({"/api/v1/operations", "/api/v1/tenants/{tenantId}/operations"})
@RequiredArgsConstructor
public class OperationsTimelineController {

    private final OperationalTimelineService operationalTimelineService;
    private final TenantAccessValidator tenantAccessValidator;

    @GetMapping("/timeline")
    public ResponseEntity<OperationalTimelineResponse> getTimeline(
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

