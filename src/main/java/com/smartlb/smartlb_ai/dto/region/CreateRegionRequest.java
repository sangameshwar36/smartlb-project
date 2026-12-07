package com.smartlb.smartlb_ai.dto.region;

import jakarta.validation.constraints.*;
import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateRegionRequest {

    @NotBlank(message = "Region identifier is required (e.g. us-east-1)")
    @Pattern(regexp = "^[a-z0-9-]+$", message = "Region ID must contain only lowercase letters, digits, and hyphens")
    private String regionId;

    @NotBlank(message = "Region display name is required")
    private String name;

    @NotBlank(message = "Geographic location is required")
    private String geographicLocation;

    @NotBlank(message = "Public entry point is required")
    private String publicEntryPoint;

    @NotBlank(message = "Management endpoint is required")
    private String managementEndpoint;

    @Min(1)
    @Max(100)
    @Builder.Default
    private Integer priority = 1;

    @Min(1)
    @Max(100)
    @Builder.Default
    private Integer weight = 50;

    @Positive(message = "Max RPS capacity must be positive")
    @Builder.Default
    private Double maxRpsCapacity = 5000.0;
}

