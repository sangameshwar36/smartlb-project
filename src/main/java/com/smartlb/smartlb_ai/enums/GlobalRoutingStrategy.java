package com.smartlb.smartlb_ai.enums;

/**
 * Strategy applied by the Global Traffic Management (GTM) abstraction
 * to select a healthy deployment region for incoming traffic.
 */
public enum GlobalRoutingStrategy {
    PRIMARY_SECONDARY,
    LATENCY_AWARE,
    WEIGHTED,
    CAPACITY_AWARE,
    FAILOVER
}

