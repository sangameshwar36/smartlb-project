package com.smartlb.smartlb_ai.service.governance;

import com.smartlb.smartlb_ai.dto.governance.ApprovalCreateRequest;
import com.smartlb.smartlb_ai.dto.governance.ApprovalDecisionRequest;
import com.smartlb.smartlb_ai.dto.governance.ApprovalResponse;
import com.smartlb.smartlb_ai.entity.ApprovalRequest;
import com.smartlb.smartlb_ai.enums.ApprovalStatus;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.ApprovalRequestRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@Service
@Slf4j
public class AdministrativeApprovalService {

    private final ApprovalRequestRepository approvalRepository;
    private final AuditLoggingService auditLoggingService;

    @Autowired
    public AdministrativeApprovalService(
            ApprovalRequestRepository approvalRepository,
            AuditLoggingService auditLoggingService) {
        this.approvalRepository = approvalRepository;
        this.auditLoggingService = auditLoggingService;
    }

    @Transactional
    public ApprovalRequest createRequest(ApprovalCreateRequest req, String requestorEmail) {
        int hours = (req.validityHours() != null && req.validityHours() > 0) ? req.validityHours() : 48;
        Instant expiresAt = Instant.now().plus(Duration.ofHours(hours));

        ApprovalRequest approval = ApprovalRequest.builder()
                .requestType(req.requestType())
                .targetResource(req.targetResource())
                .requestorEmail(requestorEmail != null ? requestorEmail : "SYSTEM")
                .status(ApprovalStatus.PENDING)
                .reason(req.reason())
                .expiresAt(expiresAt)
                .build();

        ApprovalRequest saved = approvalRepository.save(approval);
        log.info("[APPROVAL REQUEST CREATED] id={} type={} resource={} requestor={}",
                saved.getId(), saved.getRequestType(), saved.getTargetResource(), saved.getRequestorEmail());

        auditLoggingService.logEvent(
                AuditCategory.GOVERNANCE,
                "APPROVAL_REQUEST_SUBMITTED",
                requestorEmail,
                "ROLE_ADMIN",
                null,
                null,
                "ApprovalRequest",
                String.valueOf(saved.getId()),
                AuditStatus.SUCCESS,
                Map.of("requestType", saved.getRequestType().name(), "targetResource", saved.getTargetResource()),
                null,
                null);

        return saved;
    }

    @Transactional
    public ApprovalRequest processDecision(Long id, ApprovalDecisionRequest req, String approverEmail) {
        ApprovalRequest approval = approvalRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Approval request not found with id: " + id));

        if (approval.getStatus() != ApprovalStatus.PENDING) {
            throw new IllegalStateException("Cannot decide on approval request in status: " + approval.getStatus());
        }

        Instant now = Instant.now();
        if (now.isAfter(approval.getExpiresAt())) {
            approval.setStatus(ApprovalStatus.EXPIRED);
            approvalRepository.save(approval);
            throw new IllegalStateException("Approval request has expired");
        }

        // Enforce Two-Person Rule / Separation of Duties
        if (approverEmail != null && approverEmail.equalsIgnoreCase(approval.getRequestorEmail())) {
            throw new AccessDeniedException(
                    "Self-approval forbidden: Two-person rule requires an independent administrator to review and approve.");
        }

        approval.setStatus(Boolean.TRUE.equals(req.approved()) ? ApprovalStatus.APPROVED : ApprovalStatus.REJECTED);
        approval.setApproverEmail(approverEmail);
        approval.setComments(req.comments());
        approval.setDecidedAt(now);

        ApprovalRequest saved = approvalRepository.save(approval);
        log.info("[APPROVAL DECISION] id={} status={} approver={}", saved.getId(), saved.getStatus(),
                saved.getApproverEmail());

        auditLoggingService.logEvent(
                AuditCategory.GOVERNANCE,
                "APPROVAL_REQUEST_DECIDED",
                approverEmail,
                "ROLE_ADMIN",
                null,
                null,
                "ApprovalRequest",
                String.valueOf(saved.getId()),
                AuditStatus.SUCCESS,
                Map.of(
                        "status", saved.getStatus().name(),
                        "requestType", saved.getRequestType().name(),
                        "targetResource", saved.getTargetResource(),
                        "requestor", saved.getRequestorEmail()),
                null,
                null);

        return saved;
    }

    public Page<ApprovalResponse> getPendingRequests(Pageable pageable) {
        return approvalRepository.findByStatus(ApprovalStatus.PENDING, pageable).map(this::toResponse);
    }

    public Page<ApprovalResponse> getAllRequests(Pageable pageable) {
        return approvalRepository.findAll(pageable).map(this::toResponse);
    }

    public long getPendingCount() {
        return approvalRepository.countByStatus(ApprovalStatus.PENDING);
    }

    public ApprovalResponse toResponse(ApprovalRequest a) {
        return new ApprovalResponse(
                a.getId(),
                a.getRequestType(),
                a.getTargetResource(),
                a.getRequestorEmail(),
                a.getApproverEmail(),
                a.getStatus(),
                a.getReason(),
                a.getComments(),
                a.getCreatedAt(),
                a.getExpiresAt(),
                a.getDecidedAt());
    }
}
