package com.smartlb.smartlb_ai.dto.observability.stream;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TraceWaterfallDto {
    private String traceId;
    private Long tenantId;
    private Long websiteId;
    private String domain;
    private String httpMethod;
    private String path;
    private Instant timestamp;
    private long totalDurationMs;
    private int statusCode;
    private boolean success;
    private List<TraceWaterfallHop> hops;
    private String bottleneckHop;
}
