package com.smartlb.smartlb_ai.dto.governance;

import com.smartlb.smartlb_ai.enums.SecurityEventType;
import com.smartlb.smartlb_ai.enums.SecuritySeverity;

import java.time.Instant;

public record SecurityEventResponse(
        Long id,
        Instant timestamp,
        SecurityEventType eventType,
        SecuritySeverity severity,
        String sourceIp,
        String actorEmail,
        Long tenantId,
        String details,
        boolean resolved,
        String resolvedBy,
        Instant resolvedAt) {
}
