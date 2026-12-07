package com.smartlb.smartlb_ai.dto.aiops;

import lombok.Builder;
import java.time.Instant;
import java.util.List;

/**
 * Correlated AIOps incident representation.
 */
@Builder
public record AiOpsIncidentDto(
    String incidentId,
    Long tenantId,
    String title,
    String severity,
    RootCauseHypothesis hypothesis,
    RemediationStatus status,
    AutonomyMode autonomyMode,
    String remediationAction,
    List<AiOpsTimelineEntry> executionTimeline,
    Instant createdAt,
    Instant updatedAt
) {}
