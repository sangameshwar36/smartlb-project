package com.smartlb.smartlb_ai.dto.governance;

import com.smartlb.smartlb_ai.enums.ApprovalRequestType;
import com.smartlb.smartlb_ai.enums.ApprovalStatus;

import java.time.Instant;

public record ApprovalResponse(
        Long id,
        ApprovalRequestType requestType,
        String targetResource,
        String requestorEmail,
        String approverEmail,
        ApprovalStatus status,
        String reason,
        String comments,
        Instant createdAt,
        Instant expiresAt,
        Instant decidedAt) {
}
