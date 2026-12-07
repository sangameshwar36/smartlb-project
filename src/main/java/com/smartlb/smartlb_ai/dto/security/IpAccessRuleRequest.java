package com.smartlb.smartlb_ai.dto.security;

import com.smartlb.smartlb_ai.enums.IpRuleAction;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

@Builder
public record IpAccessRuleRequest(
    Long tenantId,
    Long websiteId,

    @NotBlank(message = "CIDR block is required")
    String cidrBlock,

    @NotNull(message = "Action is required")
    IpRuleAction action,

    String description,
    Integer expiresInMinutes
) {}

