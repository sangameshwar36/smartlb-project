package com.smartlb.smartlb_ai.dto.aiops;

import lombok.Builder;
import java.time.Instant;

/**
 * Single step in the closed-loop remediation execution timeline.
 */
@Builder
public record AiOpsTimelineEntry(
    Instant timestamp,
    String stage,
    String message,
    String traceId
) {}
