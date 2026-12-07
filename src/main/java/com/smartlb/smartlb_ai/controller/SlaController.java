package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.sla.*;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.sla.SlaEvaluationService;
import com.smartlb.smartlb_ai.service.sla.SlaManagementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for multi-tenant Service Level Agreement (SLA) management & enforcement.
 */
@RestController
@RequestMapping({"/api/v1/sla", "/api/v1/tenants/{tenantId}/sla"})
@RequiredArgsConstructor
public class SlaController {

    private final SlaManagementService slaManagementService;
    private final SlaEvaluationService slaEvaluationService;
    private final TenantAccessValidator tenantAccessValidator;

    @PostMapping
    public ResponseEntity<SlaResponse> createSla(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @Valid @RequestBody CreateSlaRequest request
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        SlaResponse response = slaManagementService.createSla(resolvedId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<PageResponse<SlaResponse>> listSlas(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(slaManagementService.listSlas(resolvedId, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SlaResponse> getSla(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @PathVariable Long id
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(slaManagementService.getSla(resolvedId, id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<SlaResponse> updateSla(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @PathVariable Long id,
        @Valid @RequestBody UpdateSlaRequest request
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(slaManagementService.updateSla(resolvedId, id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteSla(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @PathVariable Long id
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        slaManagementService.deleteSla(resolvedId, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/compliance")
    public ResponseEntity<SlaComplianceResponse> getCompliance(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @PathVariable Long id
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(slaManagementService.getSlaCompliance(resolvedId, id));
    }

    @GetMapping("/{id}/violations")
    public ResponseEntity<List<SlaViolationResponse>> getViolations(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @PathVariable Long id,
        @RequestParam(required = false, defaultValue = "20") Integer limit
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        // Verify ownership first
        slaManagementService.getSla(resolvedId, id);
        return ResponseEntity.ok(slaEvaluationService.getViolations(id, limit != null ? limit : 20));
    }

    @PostMapping("/{id}/evaluate")
    public ResponseEntity<SlaComplianceResponse> evaluateSla(
        @PathVariable(required = false) Long tenantId,
        @RequestParam(required = false) Long targetTenantId,
        @PathVariable Long id
    ) {
        Long resolvedId = tenantAccessValidator.resolveTenantId(tenantId != null ? tenantId : targetTenantId);
        return ResponseEntity.ok(slaManagementService.evaluateSlaManually(resolvedId, id));
    }
}

