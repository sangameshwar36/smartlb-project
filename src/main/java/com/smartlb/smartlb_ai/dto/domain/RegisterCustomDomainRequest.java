package com.smartlb.smartlb_ai.dto.domain;

import com.smartlb.smartlb_ai.validation.ValidDomain;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterCustomDomainRequest(
    @NotBlank(message = "Domain name is required")
    @Size(max = 255, message = "Domain must not exceed 255 characters")
    @ValidDomain
    String domain,

    String verificationMethod // "DNS_TXT" or "DNS_CNAME"
) {
    public RegisterCustomDomainRequest {
        if (verificationMethod == null || verificationMethod.isBlank()) {
            verificationMethod = "DNS_TXT";
        }
    }
}

