package com.smartlb.smartlb_ai.dto.aiops;

import lombok.Builder;

/**
 * Request for operator to trigger simulated incident scenarios.
 */
@Builder
public record SimulateIncidentRequest(
    Long websiteId,
    PlaybookType playbook
) {}
