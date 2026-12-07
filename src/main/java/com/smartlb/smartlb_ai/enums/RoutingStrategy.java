package com.smartlb.smartlb_ai.enums;

/**
 * Supported load-balancing routing strategies for websites.
 *
 * <p>Phase 2 manages configuration only. Algorithm execution is reserved
 * for the data plane in subsequent phases.
 */
public enum RoutingStrategy {
    ROUND_ROBIN,
    LEAST_CONNECTIONS,
    WEIGHTED_ROUND_ROBIN,
    INTELLIGENT
}
