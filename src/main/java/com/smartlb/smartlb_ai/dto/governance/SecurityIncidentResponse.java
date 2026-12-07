package com.smartlb.smartlb_ai.dto.governance;

import com.smartlb.smartlb_ai.enums.SecurityIncidentStatus;
import com.smartlb.smartlb_ai.enums.SecuritySeverity;

import java.time.Instant;

public record SecurityIncidentResponse(
        Long id,
        String incidentNumber,
        String title,
        String description,
        SecuritySeverity severity,
        SecurityIncidentStatus status,
        Long tenantId,
        String affectedResource,
        String assignedInvestigator,
        String actionsTaken,
        String resolutionNotes,
        Instant createdAt,
        Instant updatedAt,
        Instant resolvedAt) {
}
