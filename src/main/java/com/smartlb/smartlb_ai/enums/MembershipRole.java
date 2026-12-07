package com.smartlb.smartlb_ai.enums;

/**
 * Defines the role a user holds within a specific Tenant.
 *
 * <ul>
 *   <li>OWNER — created the tenant; full management rights</li>
 *   <li>MEMBER — has read/limited access to the tenant</li>
 * </ul>
 *
 * This is distinct from the global {@link Role} which governs platform-level access.
 */
public enum MembershipRole {
    OWNER,
    MEMBER
}
