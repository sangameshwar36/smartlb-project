package com.smartlb.smartlb_ai.dto.governance;

import com.smartlb.smartlb_ai.enums.SecuritySeverity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SecurityIncidentRequest(
        @NotBlank(message = "Title is required") @Size(max = 200) String title,

        @NotBlank(message = "Description is required") @Size(max = 1500) String description,

        @NotNull(message = "Severity is required") SecuritySeverity severity,

        Long tenantId,
        String affectedResource,
        String assignedInvestigator,
        String actionsTaken) {
}
