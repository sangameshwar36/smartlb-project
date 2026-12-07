package com.smartlb.smartlb_ai.dto.governance;

import com.smartlb.smartlb_ai.enums.ReviewDecision;

import java.time.Instant;

public record AccessReviewResponse(
        Long id,
        Long userId,
        String userEmail,
        String roleReviewed,
        Long tenantId,
        Long reviewerId,
        String reviewerEmail,
        ReviewDecision decision,
        String justification,
        Instant reviewDueDate,
        Instant decidedAt,
        Instant createdAt) {
}
