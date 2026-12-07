package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.anomaly.*;
import com.smartlb.smartlb_ai.service.anomaly.AnomalyManagementService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

/**
 * REST controller for multi-tenant anomaly detection, incident response,
 * circuit breaker management, and self-healing telemetry.
 */
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/websites/{websiteId}")
public class AnomalyController {

    private final AnomalyManagementService anomalyManagementService;

    public AnomalyController(AnomalyManagementService anomalyManagementService) {
        this.anomalyManagementService = anomalyManagementService;
    }

    @GetMapping("/anomalies/overview")
    public ResponseEntity<AnomalyOverviewResponse> getOverview(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        return ResponseEntity.ok(anomalyManagementService.getOverview(tenantId, websiteId));
    }

    @GetMapping("/anomalies")
    public ResponseEntity<PageResponse<AnomalyRecordResponse>> getAnomalies(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PageableDefault(size = 20, sort = "detectedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(anomalyManagementService.getAnomalies(tenantId, websiteId, pageable));
    }

    @GetMapping("/anomalies/{anomalyId}")
    public ResponseEntity<AnomalyRecordResponse> getAnomaly(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long anomalyId
    ) {
        return ResponseEntity.ok(anomalyManagementService.getAnomaly(tenantId, websiteId, anomalyId));
    }

    @PostMapping("/anomalies/evaluate")
    public ResponseEntity<List<AnomalyRecordResponse>> triggerEvaluation(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        return ResponseEntity.ok(anomalyManagementService.triggerEvaluation(tenantId, websiteId));
    }

    @GetMapping("/incidents")
    public ResponseEntity<PageResponse<IncidentResponse>> getIncidents(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(anomalyManagementService.getIncidents(tenantId, websiteId, pageable));
    }

    @GetMapping("/incidents/{incidentId}")
    public ResponseEntity<IncidentResponse> getIncident(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long incidentId
    ) {
        return ResponseEntity.ok(anomalyManagementService.getIncident(tenantId, websiteId, incidentId));
    }

    @PostMapping("/incidents/{incidentId}/acknowledge")
    public ResponseEntity<IncidentResponse> acknowledgeIncident(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long incidentId,
        Principal principal
    ) {
        String actor = (principal != null && principal.getName() != null) ? principal.getName() : "operator";
        return ResponseEntity.ok(anomalyManagementService.acknowledgeIncident(tenantId, websiteId, incidentId, actor));
    }

    @PostMapping("/incidents/{incidentId}/resolve")
    public ResponseEntity<IncidentResponse> resolveIncident(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long incidentId,
        @Valid @RequestBody(required = false) ResolveIncidentRequest request,
        Principal principal
    ) {
        String actor = (principal != null && principal.getName() != null) ? principal.getName() : "operator";
        String notes = (request != null && request.notes() != null) ? request.notes() : "Resolved via dashboard";
        return ResponseEntity.ok(anomalyManagementService.resolveIncident(tenantId, websiteId, incidentId, actor, notes));
    }

    @GetMapping("/circuit-breakers")
    public ResponseEntity<List<CircuitBreakerStatusResponse>> getCircuitBreakers(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        return ResponseEntity.ok(anomalyManagementService.getCircuitBreakers(tenantId, websiteId));
    }

    @PostMapping("/circuit-breakers/{backendId}/reset")
    public ResponseEntity<Void> resetCircuitBreaker(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long backendId
    ) {
        anomalyManagementService.resetCircuitBreaker(tenantId, websiteId, backendId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/recovery/history")
    public ResponseEntity<PageResponse<RecoveryExecutionResponse>> getRecoveryHistory(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PageableDefault(size = 20, sort = "startedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(anomalyManagementService.getRecoveryHistory(tenantId, websiteId, pageable));
    }
}
