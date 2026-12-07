package com.smartlb.smartlb_ai.dto.governance;

import jakarta.validation.constraints.NotBlank;

public record ComplianceEvidenceRequest(
        @NotBlank(message = "Control code is required") String controlCode,
        @NotBlank(message = "Title is required") String title,
        String evidenceType,
        String storageReference,
        String notes) {
}
