package com.smartlb.smartlb_ai.dto.iam;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssignRoleRequest {
    @NotNull(message = "User ID is required")
    private Long userId;

    private Long roleId; // null removes custom role and falls back to default MEMBER
}
