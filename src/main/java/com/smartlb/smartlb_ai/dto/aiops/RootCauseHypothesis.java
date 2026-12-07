package com.smartlb.smartlb_ai.dto.aiops;

import lombok.Builder;
import java.time.Instant;
import java.util.List;

/**
 * Ranked Root-Cause Hypothesis correlating operational signals across 4 domains.
 */
@Builder
public record RootCauseHypothesis(
    String hypothesisId,
    Long tenantId,
    Long websiteId,
    String title,
    String summary,
    double confidenceScore,
    CertaintyLevel certaintyLevel,
    List<String> correlatedDomains,
    List<String> correlatedSignals,
    PlaybookType recommendedPlaybook,
    String proposedAction,
    String blastRadius,
    Instant detectedAt
) {}
