package com.smartlb.smartlb_ai.dto.governance;

import com.smartlb.smartlb_ai.enums.PolicyCategory;

import java.time.Instant;

public record SecurityPolicyResponse(
        Long id,
        String policyKey,
        String name,
        PolicyCategory category,
        int version,
        String description,
        String configurationJson,
        String owner,
        boolean isActive,
        Instant createdAt,
        Instant updatedAt) {
}
