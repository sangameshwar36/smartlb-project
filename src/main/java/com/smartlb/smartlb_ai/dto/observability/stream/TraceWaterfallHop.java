package com.smartlb.smartlb_ai.dto.observability.stream;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TraceWaterfallHop {
    private String hopName;
    private String spanId;
    private String parentSpanId;
    private long startOffsetMs;
    private long durationMs;
    private String status;
    private boolean onCriticalPath;
    private Map<String, String> tags;
}
