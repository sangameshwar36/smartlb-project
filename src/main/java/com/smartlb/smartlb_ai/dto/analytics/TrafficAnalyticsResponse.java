package com.smartlb.smartlb_ai.dto.analytics;

import com.smartlb.smartlb_ai.dto.monitoring.TimeseriesDataPoint;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Data
@Builder
public class TrafficAnalyticsResponse {
    private Long tenantId;
    private long totalRequests;
    private double requestsPerSec;
    private double peakRps;
    private Instant peakRpsTimestamp;
    private Map<String, Long> statusCodeDistribution;
    private Map<String, Long> requestsByWebsite;
    private Map<String, Long> requestsByBackend;
    private List<TimeseriesDataPoint> timeseries;
    private Instant windowStart;
    private Instant windowEnd;
}

