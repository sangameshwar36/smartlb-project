package com.smartlb.smartlb_ai.dto.domain;

import com.smartlb.smartlb_ai.enums.DomainStatus;
import java.time.Instant;

/**
 * Result DTO returned by TenantDomainVerificationService after running
 * automated DNS CNAME / TXT ownership verification.
 */
public record DomainVerificationResult(
    Long domainId,
    String domain,
    DomainStatus status,
    boolean verified,
    String challengeRecord,
    String expectedValue,
    String message,
    Instant timestamp
) {}
