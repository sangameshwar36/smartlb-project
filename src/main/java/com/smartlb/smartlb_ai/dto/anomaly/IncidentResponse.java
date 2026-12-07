package com.smartlb.smartlb_ai.dto.anomaly;

import com.smartlb.smartlb_ai.entity.Incident;
import com.smartlb.smartlb_ai.enums.AnomalyCategory;
import com.smartlb.smartlb_ai.enums.AnomalySeverity;
import com.smartlb.smartlb_ai.enums.IncidentStatus;

import java.time.Instant;

public record IncidentResponse(
    Long id,
    Long tenantId,
    Long websiteId,
    Long backendId,
    AnomalyCategory category,
    AnomalySeverity severity,
    IncidentStatus status,
    String title,
    String description,
    String acknowledgedBy,
    Instant acknowledgedAt,
    String resolvedBy,
    Instant resolvedAt,
    String resolutionNotes,
    Instant createdAt,
    Instant updatedAt
) {
    public static IncidentResponse fromEntity(Incident inc) {
        return new IncidentResponse(
            inc.getId(),
            inc.getTenantId(),
            inc.getWebsiteId(),
            inc.getBackendId(),
            inc.getCategory(),
            inc.getSeverity(),
            inc.getStatus(),
            inc.getTitle(),
            inc.getDescription(),
            inc.getAcknowledgedBy(),
            inc.getAcknowledgedAt(),
            inc.getResolvedBy(),
            inc.getResolvedAt(),
            inc.getResolutionNotes(),
            inc.getCreatedAt(),
            inc.getUpdatedAt()
        );
    }
}
