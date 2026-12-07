package com.smartlb.smartlb_ai.dto.aiops;

import lombok.Builder;
import java.time.Instant;

/**
 * Result of executing an autonomous or approved remediation playbook.
 */
@Builder
public record RemediationExecutionResult(
    String incidentId,
    PlaybookType playbook,
    RemediationStatus status,
    String actionTaken,
    boolean rollbackTriggered,
    String message,
    Instant executedAt
) {}
