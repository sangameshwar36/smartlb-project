package com.smartlb.smartlb_ai.dto.region;

import com.smartlb.smartlb_ai.enums.RegionStatus;
import jakarta.validation.constraints.*;
import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateRegionRequest {

    private String name;
    private String geographicLocation;
    private String publicEntryPoint;
    private String managementEndpoint;
    private RegionStatus status;

    @Min(1)
    @Max(100)
    private Integer priority;

    @Min(1)
    @Max(100)
    private Integer weight;

    @Positive
    private Double maxRpsCapacity;

    private Boolean enabled;
}

