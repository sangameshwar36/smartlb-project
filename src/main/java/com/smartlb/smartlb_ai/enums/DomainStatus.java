package com.smartlb.smartlb_ai.enums;

/**
 * Operational lifecycle states for customer-owned custom domains.
 * Lifecycle: PENDING_VERIFICATION -> VERIFIED -> CERTIFICATE_PENDING -> ACTIVE
 * -> EXPIRING/ERROR -> DISABLED.
 */
public enum DomainStatus {
    PENDING_VERIFICATION,
    PENDING_DNS,
    VERIFIED,
    CERTIFICATE_PENDING,
    ACTIVE,
    EXPIRING,
    ERROR,
    DISABLED
}
