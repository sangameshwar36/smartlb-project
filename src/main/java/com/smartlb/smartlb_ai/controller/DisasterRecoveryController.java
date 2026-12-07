package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.dr.*;
import com.smartlb.smartlb_ai.dto.gtm.FailoverEventResponse;
import com.smartlb.smartlb_ai.service.dr.BackupRestoreService;
import com.smartlb.smartlb_ai.service.dr.DisasterRecoveryService;
import com.smartlb.smartlb_ai.service.dr.EnterpriseFailoverOrchestrator;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/dr")
@RequiredArgsConstructor
@Slf4j
public class DisasterRecoveryController {

    private final DisasterRecoveryService disasterRecoveryService;
    private final BackupRestoreService backupRestoreService;
    private final EnterpriseFailoverOrchestrator failoverOrchestrator;

    @GetMapping("/posture")
    @PreAuthorize("hasAnyRole('ADMIN', 'CUSTOMER', 'TENANT_ADMIN')")
    public ResponseEntity<InfrastructurePostureOverviewResponse> getPosture() {
        return ResponseEntity.ok(disasterRecoveryService.getInfrastructurePosture());
    }

    @GetMapping("/scenarios")
    @PreAuthorize("hasAnyRole('ADMIN', 'CUSTOMER', 'TENANT_ADMIN')")
    public ResponseEntity<List<DisasterScenarioResponse>> getScenarios() {
        return ResponseEntity.ok(disasterRecoveryService.getScenarios());
    }

    @PutMapping("/scenarios/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DisasterScenarioResponse> updateScenario(
        @PathVariable Long id,
        @Valid @RequestBody DisasterScenarioRequest request
    ) {
        return ResponseEntity.ok(disasterRecoveryService.updateScenario(id, request));
    }

    @PostMapping("/drills")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DisasterRecoveryDrillResponse> triggerDrill(
        @Valid @RequestBody TriggerDrillRequest request,
        Authentication authentication
    ) {
        String operator = authentication != null ? authentication.getName() : "ADMIN_OPERATOR";
        return ResponseEntity.status(HttpStatus.CREATED).body(disasterRecoveryService.executeDrill(request, operator));
    }

    @GetMapping("/drills")
    @PreAuthorize("hasAnyRole('ADMIN', 'CUSTOMER', 'TENANT_ADMIN')")
    public ResponseEntity<List<DisasterRecoveryDrillResponse>> getDrillHistory() {
        return ResponseEntity.ok(disasterRecoveryService.getDrillHistory());
    }

    @PostMapping("/backups")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DatabaseBackupResponse> createBackup(
        @RequestBody(required = false) CreateBackupRequest request,
        Authentication authentication
    ) {
        String operator = authentication != null ? authentication.getName() : "ADMIN_OPERATOR";
        return ResponseEntity.status(HttpStatus.CREATED).body(backupRestoreService.createBackup(request, operator));
    }

    @GetMapping("/backups")
    @PreAuthorize("hasAnyRole('ADMIN', 'CUSTOMER', 'TENANT_ADMIN')")
    public ResponseEntity<List<DatabaseBackupResponse>> listBackups() {
        return ResponseEntity.ok(backupRestoreService.listBackups());
    }

    @PostMapping("/backups/{uuid}/verify")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DatabaseBackupResponse> verifyBackup(
        @PathVariable String uuid,
        Authentication authentication
    ) {
        String operator = authentication != null ? authentication.getName() : "ADMIN_OPERATOR";
        return ResponseEntity.ok(backupRestoreService.verifyBackupIntegrity(uuid, operator));
    }

    @PostMapping("/backups/restore-drill")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<RestoreDrillResponse> triggerRestoreDrill(
        @Valid @RequestBody TriggerRestoreDrillRequest request,
        Authentication authentication
    ) {
        String operator = authentication != null ? authentication.getName() : "ADMIN_OPERATOR";
        return ResponseEntity.status(HttpStatus.CREATED).body(backupRestoreService.executeRestoreDrill(request, operator));
    }

    @GetMapping("/restore-drills")
    @PreAuthorize("hasAnyRole('ADMIN', 'CUSTOMER', 'TENANT_ADMIN')")
    public ResponseEntity<List<RestoreDrillResponse>> listRestoreDrills() {
        return ResponseEntity.ok(backupRestoreService.listRestoreDrills());
    }

    @PostMapping("/failover")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<FailoverEventResponse> executeFailover(
        @Valid @RequestBody FailoverExecutionRequest request,
        Authentication authentication
    ) {
        String operator = authentication != null ? authentication.getName() : "ADMIN_OPERATOR";
        return ResponseEntity.ok(failoverOrchestrator.executeOrchestratedFailover(request, operator));
    }

    @GetMapping("/failover/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'CUSTOMER', 'TENANT_ADMIN')")
    public ResponseEntity<List<FailoverEventResponse>> getFailoverHistory() {
        return ResponseEntity.ok(failoverOrchestrator.getRecentFailovers());
    }
}

