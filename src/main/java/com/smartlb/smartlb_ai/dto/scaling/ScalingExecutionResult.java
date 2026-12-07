package com.smartlb.smartlb_ai.dto.scaling;

import com.smartlb.smartlb_ai.enums.ScalingOperationStatus;

import java.time.Instant;

/**
 * Result returned after evaluating and executing an auto-scaling cycle.
 */
public record ScalingExecutionResult(
    Long websiteId,
    ScalingDecision decision,
    ScalingOperationStatus status,
    int initialReplicas,
    int finalReplicas,
    String message,
    Instant timestamp
) {}
