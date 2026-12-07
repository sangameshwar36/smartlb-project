package com.smartlb.smartlb_ai.dto.domain;

import com.smartlb.smartlb_ai.enums.DomainStatus;

import java.time.Instant;

public record VerifyDomainResponse(
    Long domainId,
    String domain,
    DomainStatus status,
    boolean verified,
    String message,
    Instant checkedAt
) {}

