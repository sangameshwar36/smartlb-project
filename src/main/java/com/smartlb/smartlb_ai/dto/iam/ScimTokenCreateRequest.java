package com.smartlb.smartlb_ai.dto.iam;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScimTokenCreateRequest {
    @NotBlank(message = "Token name is required")
    private String name;

    private Instant expiresAt;
}
