package com.smartlb.smartlb_ai.dto.monitoring;

import com.smartlb.smartlb_ai.enums.HealthStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder
public class HealthEventResponse {
    private final Long id;
    private final Long websiteId;
    private final Long backendId;
    private final String backendName;
    private final HealthStatus previousStatus;
    private final HealthStatus newStatus;
    private final String reason;
    private final Instant timestamp;
}
