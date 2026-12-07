package com.smartlb.smartlb_ai.dto.gtm;

import com.smartlb.smartlb_ai.entity.GlobalRoutingConfiguration;
import com.smartlb.smartlb_ai.enums.GlobalRoutingStrategy;
import lombok.*;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GlobalRoutingConfigResponse {

    private Long id;
    private Long websiteId;
    private Long tenantId;
    private GlobalRoutingStrategy strategy;
    private String primaryRegionId;
    private String secondaryRegionId;
    private Integer failoverThreshold;
    private Integer cooldownSeconds;
    private Instant createdAt;
    private Instant updatedAt;

    public static GlobalRoutingConfigResponse fromEntity(GlobalRoutingConfiguration c) {
        return GlobalRoutingConfigResponse.builder()
            .id(c.getId())
            .websiteId(c.getWebsiteId())
            .tenantId(c.getTenantId())
            .strategy(c.getStrategy())
            .primaryRegionId(c.getPrimaryRegionId())
            .secondaryRegionId(c.getSecondaryRegionId())
            .failoverThreshold(c.getFailoverThreshold())
            .cooldownSeconds(c.getCooldownSeconds())
            .createdAt(c.getCreatedAt())
            .updatedAt(c.getUpdatedAt())
            .build();
    }
}

