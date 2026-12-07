package com.smartlb.smartlb_ai.enums;

/**
 * Action taken by the programmable L7 edge rules engine upon rule match.
 */
public enum EdgeRuleAction {
    ALLOW,
    BLOCK,
    CHALLENGE,
    RATE_LIMIT,
    TRANSFORM
}
