package com.smartlb.smartlb_ai.dto.governance;

import jakarta.validation.constraints.NotNull;

public record ApprovalDecisionRequest(
        @NotNull(message = "Decision (approved/rejected) is required") Boolean approved,
        String comments) {
}
