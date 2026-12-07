package com.smartlb.smartlb_ai.enums;

/**
 * Defines the roles available in SmartLB-AI.
 *
 * <ul>
 *   <li>ADMIN — platform administrator with full access</li>
 *   <li>CUSTOMER — standard tenant owner/member</li>
 * </ul>
 *
 * Public registration may only assign CUSTOMER.
 * ADMIN must be assigned out-of-band by another administrator.
 */
public enum Role {
    ADMIN,
    CUSTOMER
}
