package com.smartlb.smartlb_ai.dto.governance;

import java.time.Instant;

public record ComplianceEvidenceResponse(
        Long id,
        String controlCode,
        String title,
        String evidenceType,
        Instant collectedAt,
        String collectedBy,
        String storageReference,
        String status,
        String notes) {
}
