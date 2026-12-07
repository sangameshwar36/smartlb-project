package com.smartlb.smartlb_ai.enums;

/**
 * Categorical outcome returned by the scaling decision engine.
 */
public enum ScalingDecisionType {
    NO_ACTION,
    SCALE_UP,
    SCALE_DOWN,
    BLOCKED_BY_SAFETY_RULE,
    WAITING_FOR_COOLDOWN,
    INSUFFICIENT_METRICS
}
