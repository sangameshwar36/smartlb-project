package com.smartlb.smartlb_ai.enums;

/**
 * Operational lifecycle status of an incident across SRE and self-healing operations.
 */
public enum IncidentStatus {
    OPEN,
    INVESTIGATING,
    ACKNOWLEDGED,
    MITIGATING,
    CONTAINED,
    RESOLVED,
    CLOSED,
    FALSE_POSITIVE
}

