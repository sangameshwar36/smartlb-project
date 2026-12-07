package com.smartlb.smartlb_ai.dto.analytics;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

@Data
@Builder
public class OperationalTimelineResponse {
    private Long tenantId;
    private Long websiteId;
    private int totalEvents;
    private Instant windowStart;
    private Instant windowEnd;
    private List<OperationalEventResponse> events;
}

