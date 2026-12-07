package com.smartlb.smartlb_ai.dto.governance;

import com.smartlb.smartlb_ai.enums.ReviewDecision;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AccessReviewDecisionRequest(
        @NotNull(message = "Decision is required") ReviewDecision decision,

        @Size(max = 500) String justification) {
}
