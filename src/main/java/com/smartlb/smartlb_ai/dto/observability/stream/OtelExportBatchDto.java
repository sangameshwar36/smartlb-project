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
public class OtelExportBatchDto {
    private String resourceServiceName;
    private String environment;
    private int spanCount;
    private boolean tailSampled;
    private String samplingReason;
    private List<Map<String, Object>> spans;
}
