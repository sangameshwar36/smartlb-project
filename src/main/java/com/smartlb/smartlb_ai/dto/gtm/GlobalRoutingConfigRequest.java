package com.smartlb.smartlb_ai.dto.gtm;

import com.smartlb.smartlb_ai.enums.GlobalRoutingStrategy;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GlobalRoutingConfigRequest {

    private Long websiteId;
    private Long tenantId;

    @NotNull(message = "Routing strategy is required")
    private GlobalRoutingStrategy strategy;

    @NotBlank(message = "Primary region ID is required")
    private String primaryRegionId;

    private String secondaryRegionId;

    @Min(1)
    @Builder.Default
    private Integer failoverThreshold = 3;

    @Min(10)
    @Builder.Default
    private Integer cooldownSeconds = 300;
}

