package com.smartlb.smartlb_ai.service.governance;

import com.smartlb.smartlb_ai.dto.governance.ApprovalCreateRequest;
import com.smartlb.smartlb_ai.dto.governance.ApprovalDecisionRequest;
import com.smartlb.smartlb_ai.entity.ApprovalRequest;
import com.smartlb.smartlb_ai.enums.ApprovalRequestType;
import com.smartlb.smartlb_ai.enums.ApprovalStatus;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.repository.ApprovalRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AdministrativeApprovalService Unit Tests")
class AdministrativeApprovalServiceTest {

    @Mock
    private ApprovalRequestRepository approvalRepository;

    @Mock
    private AuditLoggingService auditLoggingService;

    private AdministrativeApprovalService approvalService;

    @BeforeEach
    void setUp() {
        approvalService = new AdministrativeApprovalService(approvalRepository, auditLoggingService);
    }

    @Test
    @DisplayName("createRequest creates pending request with future expiration")
    void createRequest_Success() {
        when(approvalRepository.save(any(ApprovalRequest.class))).thenAnswer(i -> {
            ApprovalRequest req = i.getArgument(0);
            req.setId(10L);
            return req;
        });

        ApprovalCreateRequest createReq = new ApprovalCreateRequest(
                ApprovalRequestType.PRIVILEGED_ROLE_ASSIGNMENT,
                "user:101",
                "Promote to ADMIN",
                24);

        ApprovalRequest result = approvalService.createRequest(createReq, "requester@smartlb.ai");

        assertThat(result.getId()).isEqualTo(10L);
        assertThat(result.getRequestType()).isEqualTo(ApprovalRequestType.PRIVILEGED_ROLE_ASSIGNMENT);
        assertThat(result.getStatus()).isEqualTo(ApprovalStatus.PENDING);
        assertThat(result.getExpiresAt()).isAfter(Instant.now());

        verify(auditLoggingService).logEvent(
                eq(AuditCategory.GOVERNANCE),
                eq("APPROVAL_REQUEST_SUBMITTED"),
                eq("requester@smartlb.ai"),
                anyString(),
                isNull(),
                isNull(),
                eq("ApprovalRequest"),
                eq("10"),
                eq(AuditStatus.SUCCESS),
                anyMap(),
                isNull(),
                isNull());
    }

    @Test
    @DisplayName("Two-person rule: Self-approval is rejected with AccessDeniedException")
    void selfApproval_ThrowsAccessDeniedException() {
        ApprovalRequest request = ApprovalRequest.builder()
                .id(20L)
                .requestType(ApprovalRequestType.TENANT_SUSPENSION)
                .targetResource("tenant:5")
                .requestorEmail("admin1@smartlb.ai")
                .status(ApprovalStatus.PENDING)
                .expiresAt(Instant.now().plus(24, ChronoUnit.HOURS))
                .build();

        when(approvalRepository.findById(20L)).thenReturn(Optional.of(request));

        ApprovalDecisionRequest decisionReq = new ApprovalDecisionRequest(true, "I approve my own request");

        assertThatThrownBy(() -> approvalService.processDecision(20L, decisionReq, "admin1@smartlb.ai"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Self-approval forbidden");
    }

    @Test
    @DisplayName("Expired approval request is rejected and marked EXPIRED")
    void expiredRequest_ThrowsIllegalStateException() {
        ApprovalRequest request = ApprovalRequest.builder()
                .id(30L)
                .requestType(ApprovalRequestType.MANUAL_QUOTA_OVERRIDE)
                .targetResource("tenant:9")
                .requestorEmail("admin1@smartlb.ai")
                .status(ApprovalStatus.PENDING)
                .expiresAt(Instant.now().minus(2, ChronoUnit.HOURS)) // Expired 2h ago
                .build();

        when(approvalRepository.findById(30L)).thenReturn(Optional.of(request));

        ApprovalDecisionRequest decisionReq = new ApprovalDecisionRequest(true, "Approve override");

        assertThatThrownBy(() -> approvalService.processDecision(30L, decisionReq, "admin2@smartlb.ai"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("expired");

        assertThat(request.getStatus()).isEqualTo(ApprovalStatus.EXPIRED);
        verify(approvalRepository).save(request);
    }

    @Test
    @DisplayName("Independent admin can approve request successfully")
    void validApproval_Success() {
        ApprovalRequest request = ApprovalRequest.builder()
                .id(40L)
                .requestType(ApprovalRequestType.SECURITY_POLICY_UPDATE)
                .targetResource("policy:AUTH_LOCKOUT")
                .requestorEmail("admin1@smartlb.ai")
                .status(ApprovalStatus.PENDING)
                .expiresAt(Instant.now().plus(12, ChronoUnit.HOURS))
                .build();

        when(approvalRepository.findById(40L)).thenReturn(Optional.of(request));
        when(approvalRepository.save(any(ApprovalRequest.class))).thenAnswer(i -> i.getArgument(0));

        ApprovalDecisionRequest decisionReq = new ApprovalDecisionRequest(true, "Policy change verified and approved");

        ApprovalRequest approved = approvalService.processDecision(40L, decisionReq, "admin2@smartlb.ai");

        assertThat(approved.getStatus()).isEqualTo(ApprovalStatus.APPROVED);
        assertThat(approved.getApproverEmail()).isEqualTo("admin2@smartlb.ai");
        assertThat(approved.getDecidedAt()).isNotNull();
    }
}
