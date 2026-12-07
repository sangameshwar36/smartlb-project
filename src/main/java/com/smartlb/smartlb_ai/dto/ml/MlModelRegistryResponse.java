package com.smartlb.smartlb_ai.dto.ml;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MlModelRegistryResponse {
    private String activeModelId;
    private String shadowModelId;
    private List<MlModelMetadataDto> models;
}
