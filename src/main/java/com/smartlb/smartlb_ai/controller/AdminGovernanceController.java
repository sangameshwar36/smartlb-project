package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.governance.*;
import com.smartlb.smartlb_ai.entity.ApprovalRequest;
import com.smartlb.smartlb_ai.entity.ComplianceEvidence;
import com.smartlb.smartlb_ai.entity.RetentionPolicy;
import com.smartlb.smartlb_ai.entity.SecurityIncident;
import com.smartlb.smartlb_ai.entity.SecurityPolicy;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.SecurityIncidentStatus;
import com.smartlb.smartlb_ai.enums.SecuritySeverity;
import com.smartlb.smartlb_ai.service.governance.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/governance")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Slf4j
public class AdminGovernanceController {

    private final AuditLoggingService auditLoggingService;
    private final SecurityMonitoringService securityMonitoringService;
    private final SecurityIncidentService securityIncidentService;
    private final AccessReviewService accessReviewService;
    private final GovernancePolicyService governancePolicyService;
    private final ComplianceEvidenceService complianceEvidenceService;
    private final AdministrativeApprovalService administrativeApprovalService;
    private final DataRetentionService dataRetentionService;

    // ==========================================
    // 1. Overview
    // ==========================================
    @GetMapping("/overview")
    public ResponseEntity<GovernanceOverviewResponse> getOverview() {
        GovernanceOverviewResponse overview = new GovernanceOverviewResponse(
                auditLoggingService.getRecentAuditLogs().size(),
                securityMonitoringService.getUnresolvedCount(),
                securityIncidentService.getOpenIncidentCount(),
                accessReviewService.getPendingCount(),
                administrativeApprovalService.getPendingCount(),
                complianceEvidenceService.countControls(),
                complianceEvidenceService.countValidEvidence(),
                governancePolicyService.getActivePolicyCount());
        return ResponseEntity.ok(overview);
    }

    // ==========================================
    // 2. Audit Logs & Export
    // ==========================================
    @GetMapping("/audit-logs")
    public ResponseEntity<Page<AuditEventResponse>> getAuditLogs(
            @RequestParam(required = false) AuditCategory category,
            @RequestParam(required = false) Long tenantId,
            @RequestParam(required = false) String actorEmail,
            @PageableDefault(size = 20, sort = "timestamp", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(auditLoggingService.getAuditLogs(category, tenantId, actorEmail, pageable));
    }

    @GetMapping("/audit-logs/export")
    public ResponseEntity<String> exportAuditLogs(
            @RequestParam(defaultValue = "csv") String format) {
        var events = auditLoggingService.getRecentAuditLogs();
        if ("json".equalsIgnoreCase(format)) {
            // Convert responses back or serialize
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"audit_logs.json\"")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(events.toString());
        }

        // Export as CSV
        StringBuilder sb = new StringBuilder();
        sb.append(
                "EventId,Timestamp,Category,Action,ActorEmail,ActorRole,TenantId,ResourceType,ResourceId,Status,SourceIp\n");
        for (var e : events) {
            sb.append(e.eventId()).append(",")
                    .append(e.timestamp()).append(",")
                    .append(e.category()).append(",")
                    .append(e.action()).append(",")
                    .append(e.actorEmail()).append(",")
                    .append(e.actorRole()).append(",")
                    .append(e.tenantId() != null ? e.tenantId() : "").append(",")
                    .append(e.resourceType() != null ? e.resourceType() : "").append(",")
                    .append(e.resourceId() != null ? e.resourceId() : "").append(",")
                    .append(e.status()).append(",")
                    .append(e.sourceIp() != null ? e.sourceIp() : "").append("\n");
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"audit_logs.csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(sb.toString());
    }

    // ==========================================
    // 3. Security Events
    // ==========================================
    @GetMapping("/security-events")
    public ResponseEntity<Page<SecurityEventResponse>> getSecurityEvents(
            @RequestParam(required = false) SecuritySeverity severity,
            @RequestParam(defaultValue = "false") boolean unresolvedOnly,
            @PageableDefault(size = 20, sort = "timestamp", direction = Sort.Direction.DESC) Pageable pageable) {
        if (unresolvedOnly) {
            return ResponseEntity.ok(securityMonitoringService.getUnresolvedEvents(pageable));
        } else if (severity != null) {
            return ResponseEntity.ok(securityMonitoringService.getEventsBySeverity(severity, pageable));
        }
        return ResponseEntity.ok(securityMonitoringService.getAllEvents(pageable));
    }

    @PutMapping("/security-events/{id}/resolve")
    public ResponseEntity<SecurityEventResponse> resolveSecurityEvent(
            @PathVariable Long id,
            Authentication auth) {
        String adminEmail = auth != null ? auth.getName() : "ADMIN";
        var resolved = securityMonitoringService.resolveSecurityEvent(id, adminEmail);
        return ResponseEntity.ok(securityMonitoringService.toResponse(resolved));
    }

    // ==========================================
    // 4. Security Incidents
    // ==========================================
    @GetMapping("/incidents")
    public ResponseEntity<Page<SecurityIncidentResponse>> getIncidents(
            @RequestParam(required = false) SecurityIncidentStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        if (status != null) {
            return ResponseEntity.ok(securityIncidentService.getIncidentsByStatus(status, pageable));
        }
        return ResponseEntity.ok(securityIncidentService.getIncidents(pageable));
    }

    @GetMapping("/incidents/{id}")
    public ResponseEntity<SecurityIncidentResponse> getIncidentById(@PathVariable Long id) {
        return ResponseEntity.ok(securityIncidentService.getIncidentById(id));
    }

    @PostMapping("/incidents")
    public ResponseEntity<SecurityIncidentResponse> createIncident(
            @Valid @RequestBody SecurityIncidentRequest req) {
        SecurityIncident incident = securityIncidentService.createIncident(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(securityIncidentService.toResponse(incident));
    }

    @PutMapping("/incidents/{id}/status")
    public ResponseEntity<SecurityIncidentResponse> updateIncidentStatus(
            @PathVariable Long id,
            @RequestParam SecurityIncidentStatus status,
            @RequestParam(required = false) String actionsTaken,
            @RequestParam(required = false) String resolutionNotes) {
        SecurityIncident incident = securityIncidentService.updateStatus(id, status, actionsTaken, resolutionNotes);
        return ResponseEntity.ok(securityIncidentService.toResponse(incident));
    }

    @PutMapping("/incidents/{id}/assign")
    public ResponseEntity<SecurityIncidentResponse> assignInvestigator(
            @PathVariable Long id,
            @RequestParam String investigatorEmail) {
        SecurityIncident incident = securityIncidentService.assignInvestigator(id, investigatorEmail);
        return ResponseEntity.ok(securityIncidentService.toResponse(incident));
    }

    // ==========================================
    // 5. Access Reviews
    // ==========================================
    @GetMapping("/access-reviews")
    public ResponseEntity<Page<AccessReviewResponse>> getAccessReviews(
            @RequestParam(defaultValue = "true") boolean pendingOnly,
            @PageableDefault(size = 20, sort = "reviewDueDate", direction = Sort.Direction.ASC) Pageable pageable) {
        if (pendingOnly) {
            return ResponseEntity.ok(accessReviewService.getPendingReviews(pageable));
        }
        return ResponseEntity.ok(accessReviewService.getAllReviews(pageable));
    }

    @PostMapping("/access-reviews/generate")
    public ResponseEntity<Map<String, Object>> generateAccessReviews() {
        int count = accessReviewService.generateAccessReviews();
        return ResponseEntity.ok(Map.of("message", "Generated access reviews", "count", count));
    }

    @PutMapping("/access-reviews/{id}/decide")
    public ResponseEntity<AccessReviewResponse> decideAccessReview(
            @PathVariable Long id,
            @Valid @RequestBody AccessReviewDecisionRequest req,
            Authentication auth) {
        String reviewerEmail = auth != null ? auth.getName() : "ADMIN";
        var decided = accessReviewService.recordDecision(id, req, reviewerEmail, null);
        return ResponseEntity.ok(accessReviewService.toResponse(decided));
    }

    // ==========================================
    // 6. Security Policies
    // ==========================================
    @GetMapping("/policies")
    public ResponseEntity<List<SecurityPolicyResponse>> getPolicies() {
        return ResponseEntity.ok(governancePolicyService.getAllPolicies());
    }

    @PostMapping("/policies")
    public ResponseEntity<SecurityPolicyResponse> savePolicy(
            @Valid @RequestBody SecurityPolicyRequest req,
            Authentication auth) {
        String adminEmail = auth != null ? auth.getName() : "ADMIN";
        SecurityPolicy saved = governancePolicyService.saveOrUpdatePolicy(req, adminEmail);
        return ResponseEntity.ok(governancePolicyService.toResponse(saved));
    }

    // ==========================================
    // 7. Compliance Controls & Evidence
    // ==========================================
    @GetMapping("/compliance/controls")
    public ResponseEntity<List<ComplianceControlResponse>> getComplianceControls() {
        return ResponseEntity.ok(complianceEvidenceService.getAllControls());
    }

    @GetMapping("/compliance/evidence")
    public ResponseEntity<?> getComplianceEvidence(
            @RequestParam(required = false) String controlCode,
            @PageableDefault(size = 20, sort = "collectedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        if (controlCode != null && !controlCode.isBlank()) {
            return ResponseEntity.ok(complianceEvidenceService.getEvidenceForControl(controlCode));
        }
        return ResponseEntity.ok(complianceEvidenceService.getAllEvidence(pageable));
    }

    @PostMapping("/compliance/evidence")
    public ResponseEntity<ComplianceEvidenceResponse> registerEvidence(
            @Valid @RequestBody ComplianceEvidenceRequest req,
            Authentication auth) {
        String adminEmail = auth != null ? auth.getName() : "ADMIN";
        ComplianceEvidence saved = complianceEvidenceService.registerEvidence(req, adminEmail);
        return ResponseEntity.status(HttpStatus.CREATED).body(complianceEvidenceService.toEvidenceResponse(saved));
    }

    // ==========================================
    // 8. Administrative Approvals (Two-Person Rule)
    // ==========================================
    @GetMapping("/approvals")
    public ResponseEntity<Page<ApprovalResponse>> getApprovals(
            @RequestParam(defaultValue = "true") boolean pendingOnly,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        if (pendingOnly) {
            return ResponseEntity.ok(administrativeApprovalService.getPendingRequests(pageable));
        }
        return ResponseEntity.ok(administrativeApprovalService.getAllRequests(pageable));
    }

    @PostMapping("/approvals")
    public ResponseEntity<ApprovalResponse> createApproval(
            @Valid @RequestBody ApprovalCreateRequest req,
            Authentication auth) {
        String requestorEmail = auth != null ? auth.getName() : "ADMIN";
        ApprovalRequest approval = administrativeApprovalService.createRequest(req, requestorEmail);
        return ResponseEntity.status(HttpStatus.CREATED).body(administrativeApprovalService.toResponse(approval));
    }

    @PutMapping("/approvals/{id}/decide")
    public ResponseEntity<ApprovalResponse> decideApproval(
            @PathVariable Long id,
            @Valid @RequestBody ApprovalDecisionRequest req,
            Authentication auth) {
        String approverEmail = auth != null ? auth.getName() : "ADMIN";
        ApprovalRequest decided = administrativeApprovalService.processDecision(id, req, approverEmail);
        return ResponseEntity.ok(administrativeApprovalService.toResponse(decided));
    }

    // ==========================================
    // 9. Data Retention & Pruning
    // ==========================================
    @GetMapping("/retention/policies")
    public ResponseEntity<List<RetentionPolicy>> getRetentionPolicies() {
        return ResponseEntity.ok(dataRetentionService.getAllRetentionPolicies());
    }

    @PutMapping("/retention/policies/{category}/legal-hold")
    public ResponseEntity<RetentionPolicy> setLegalHold(
            @PathVariable String category,
            @RequestParam boolean hold,
            Authentication auth) {
        String adminEmail = auth != null ? auth.getName() : "ADMIN";
        RetentionPolicy policy = dataRetentionService.setLegalHold(category, hold, adminEmail);
        return ResponseEntity.ok(policy);
    }

    @PostMapping("/retention/prune")
    public ResponseEntity<Map<String, Long>> executePruning() {
        Map<String, Long> summary = dataRetentionService.executePruning();
        return ResponseEntity.ok(summary);
    }
}
