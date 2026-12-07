package com.smartlb.smartlb_ai.dto.governance;

public record ComplianceControlResponse(
        Long id,
        String controlCode,
        String title,
        String category,
        String description,
        String requirementSummary) {
}
