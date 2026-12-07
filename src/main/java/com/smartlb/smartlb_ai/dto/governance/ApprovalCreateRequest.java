package com.smartlb.smartlb_ai.dto.governance;

import com.smartlb.smartlb_ai.enums.ApprovalRequestType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ApprovalCreateRequest(
        @NotNull(message = "Request type is required") ApprovalRequestType requestType,
        @NotBlank(message = "Target resource is required") String targetResource,
        @NotBlank(message = "Reason is required") String reason,
        Integer validityHours) {
}
