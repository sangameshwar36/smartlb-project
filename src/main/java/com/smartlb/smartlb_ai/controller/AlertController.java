package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.alert.AcknowledgeAlertRequest;
import com.smartlb.smartlb_ai.dto.alert.AlertResponse;
import com.smartlb.smartlb_ai.dto.alert.ResolveAlertRequest;
import com.smartlb.smartlb_ai.enums.AlertSeverity;
import com.smartlb.smartlb_ai.enums.AlertStatus;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.alert.AlertingService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

/**
 * REST controller for operational and SLA alerts, acknowledgments, and resolutions.
 */
@RestController
@RequestMapping({"/api/v1/alerts", "/api/v1/tenants/{tenantId}/alerts"})
@RequiredArgsConstructor
public class AlertController {

    private final AlertingService alertingService;
    private final TenantAccessValidator tenantAccessValidator;

    @GetMapping
    public ResponseEntity<Page<AlertResponse>> getAlerts(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @RequestParam(required = false) AlertStatus status,
        @RequestParam(required = false) AlertSeverity severity,
        @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(alertingService.getTenantAlerts(resolvedId, status, severity, pageable));
    }

    @PostMapping("/{id}/acknowledge")
    public ResponseEntity<AlertResponse> acknowledgeAlert(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @PathVariable Long id,
        @RequestBody(required = false) AcknowledgeAlertRequest request,
        Principal principal
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        String username = (request != null && request.getAcknowledgedBy() != null)
            ? request.getAcknowledgedBy()
            : (principal != null ? principal.getName() : "system");
        return ResponseEntity.ok(alertingService.acknowledgeAlert(resolvedId, id, username));
    }

    @PostMapping("/{id}/resolve")
    public ResponseEntity<AlertResponse> resolveAlert(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @PathVariable Long id,
        @RequestBody(required = false) ResolveAlertRequest request,
        Principal principal
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        String username = (request != null && request.getResolvedBy() != null)
            ? request.getResolvedBy()
            : (principal != null ? principal.getName() : "system");
        String notes = request != null ? request.getResolutionNotes() : null;
        return ResponseEntity.ok(alertingService.resolveAlert(resolvedId, id, username, notes));
    }
}

