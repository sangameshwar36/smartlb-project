package com.smartlb.smartlb_ai.dto.ml;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MlModelMetadataDto {
    private String modelId;
    private String algorithm;
    private String version;
    private String status; // ACTIVE, SHADOW, RETIRED
    private Map<String, Object> metrics;
    private String trainingWindow;
    private String trainedAt;
}
