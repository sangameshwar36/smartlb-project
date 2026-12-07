package com.smartlb.smartlb_ai.dto.governance;

import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;

import java.time.Instant;

public record AuditEventResponse(
        Long id,
        String eventId,
        Instant timestamp,
        Long actorId,
        String actorEmail,
        String actorRole,
        Long tenantId,
        String action,
        AuditCategory category,
        String resourceType,
        String resourceId,
        AuditStatus status,
        String sourceIp,
        String correlationId,
        String metadataJson) {
}
