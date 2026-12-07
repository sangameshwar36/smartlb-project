package com.smartlb.smartlb_ai.dto.multicloud;

import com.smartlb.smartlb_ai.enums.CloudProvider;

/**
 * Result of a normalized multi-cloud target security & health check.
 */
public record CloudTargetHealthCheckResult(
    String host,
    int port,
    CloudProvider provider,
    boolean isAllowed,
    boolean isMetadataBlocked,
    String message
) {}
