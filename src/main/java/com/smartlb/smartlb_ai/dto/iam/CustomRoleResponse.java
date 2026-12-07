package com.smartlb.smartlb_ai.dto.iam;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomRoleResponse {
    private Long id;
    private Long tenantId;
    private String name;
    private String description;
    private Set<String> permissions;
    private Instant createdAt;
    private Instant updatedAt;
}
