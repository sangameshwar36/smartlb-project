package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.iac.DeclarativeManifestDto;
import com.smartlb.smartlb_ai.dto.iac.IacApplyResult;
import com.smartlb.smartlb_ai.dto.iac.IacPlanResult;
import com.smartlb.smartlb_ai.service.developer.DeclarativeConfigSyncService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/iac")
@RequiredArgsConstructor
@Slf4j
public class DeclarativeIacController {

    private final DeclarativeConfigSyncService syncService;

    @PostMapping("/plan")
    public ResponseEntity<IacPlanResult> plan(
        @PathVariable Long tenantId,
        @Valid @RequestBody DeclarativeManifestDto manifest
    ) {
        log.info("Generating declarative IaC plan for tenant: {}", tenantId);
        return ResponseEntity.ok(syncService.plan(tenantId, manifest));
    }

    @PostMapping("/apply")
    public ResponseEntity<IacApplyResult> apply(
        @PathVariable Long tenantId,
        @Valid @RequestBody DeclarativeManifestDto manifest
    ) {
        log.info("Applying declarative IaC manifest for tenant: {}", tenantId);
        return ResponseEntity.ok(syncService.apply(tenantId, manifest));
    }

    @GetMapping("/export")
    public ResponseEntity<DeclarativeManifestDto> export(@PathVariable Long tenantId) {
        log.info("Exporting live declarative IaC manifest for tenant: {}", tenantId);
        return ResponseEntity.ok(syncService.export(tenantId));
    }
}
