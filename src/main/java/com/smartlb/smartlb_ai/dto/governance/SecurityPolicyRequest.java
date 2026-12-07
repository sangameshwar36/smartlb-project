package com.smartlb.smartlb_ai.dto.governance;

import com.smartlb.smartlb_ai.enums.PolicyCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SecurityPolicyRequest(
        @NotBlank(message = "Policy key is required") @Size(max = 60) String policyKey,

        @NotBlank(message = "Name is required") @Size(max = 100) String name,

        @NotNull(message = "Category is required") PolicyCategory category,

        @Size(max = 500) String description,

        @Size(max = 2000) String configurationJson,

        boolean isActive) {
}
