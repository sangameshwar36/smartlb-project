package com.smartlb.smartlb_ai.dto.iam;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashSet;
import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomRoleRequest {

    @NotBlank(message = "Role name is required")
    @Size(max = 64, message = "Role name must not exceed 64 characters")
    private String name;

    @Size(max = 255, message = "Description must not exceed 255 characters")
    private String description;

    @NotEmpty(message = "At least one permission is required")
    @Builder.Default
    private Set<String> permissions = new HashSet<>();
}
