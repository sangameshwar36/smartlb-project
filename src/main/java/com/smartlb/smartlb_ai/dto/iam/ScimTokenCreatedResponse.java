package com.smartlb.smartlb_ai.dto.iam;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScimTokenCreatedResponse {
    private Long id;
    private Long tenantId;
    private String name;
    private String tokenPrefix;
    private String rawToken; // Displayed only ONCE upon creation
    private boolean active;
    private Instant createdAt;
    private Instant expiresAt;
}
