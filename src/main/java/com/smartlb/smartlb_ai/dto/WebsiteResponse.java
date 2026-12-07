package com.smartlb.smartlb_ai.dto;

import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;

import java.time.Instant;

/**
 * Safe public representation of a managed website.
 */
public record WebsiteResponse(
    Long id,
    Long tenantId,
    String name,
    String domain,
    String description,
    WebsiteStatus status,
    int serverCount,
    RoutingStrategy routingStrategy,
    Instant createdAt,
    Instant updatedAt,
    boolean domainVerified,
    /** DNS name for the TXT challenge; null once the domain is verified. */
    String verificationRecordName,
    /** TXT value to publish; null once the domain is verified. */
    String verificationToken
) {}
