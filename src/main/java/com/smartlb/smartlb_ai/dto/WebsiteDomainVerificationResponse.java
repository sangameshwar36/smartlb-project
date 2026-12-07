package com.smartlb.smartlb_ai.dto;

import java.time.Instant;

/**
 * Outcome of a website primary-domain ownership check.
 */
public record WebsiteDomainVerificationResponse(
    Long websiteId,
    String domain,
    boolean verified,
    String verificationRecordName,
    String verificationToken,
    String message,
    Instant checkedAt
) {}
