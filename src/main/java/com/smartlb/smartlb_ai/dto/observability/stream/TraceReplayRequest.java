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
public class TraceReplayRequest {
    @Builder.Default
    private boolean simulateEdgeRules = true;

    @Builder.Default
    private boolean simulateRoutingStrategy = true;

    private String overridePath;
    private String overrideClientIp;
    private Map<String, String> overrideHeaders;
}
