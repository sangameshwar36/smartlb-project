package com.smartlb.smartlb_ai.dto.region;

import com.smartlb.smartlb_ai.entity.DeploymentRegion;
import com.smartlb.smartlb_ai.enums.RegionStatus;
import lombok.*;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegionResponse {

    private Long id;
    private String regionId;
    private String name;
    private String geographicLocation;
    private String publicEntryPoint;
    private String managementEndpoint;
    private RegionStatus status;
    private Integer priority;
    private Integer weight;
    private Double maxRpsCapacity;
    private Double currentRps;
    private Integer activeConnections;
    private Double avgLatencyMs;
    private Double errorRatePct;
    private Integer consecutiveHealthFailures;
    private Instant lastHealthCheckTime;
    private boolean enabled;
    private Instant createdAt;
    private Instant updatedAt;

    public static RegionResponse fromEntity(DeploymentRegion r) {
        return RegionResponse.builder()
            .id(r.getId())
            .regionId(r.getRegionId())
            .name(r.getName())
            .geographicLocation(r.getGeographicLocation())
            .publicEntryPoint(r.getPublicEntryPoint())
            .managementEndpoint(r.getManagementEndpoint())
            .status(r.getStatus())
            .priority(r.getPriority())
            .weight(r.getWeight())
            .maxRpsCapacity(r.getMaxRpsCapacity())
            .currentRps(r.getCurrentRps())
            .activeConnections(r.getActiveConnections())
            .avgLatencyMs(r.getAvgLatencyMs())
            .errorRatePct(r.getErrorRatePct())
            .consecutiveHealthFailures(r.getConsecutiveHealthFailures())
            .lastHealthCheckTime(r.getLastHealthCheckTime())
            .enabled(r.isEnabled())
            .createdAt(r.getCreatedAt())
            .updatedAt(r.getUpdatedAt())
            .build();
    }
}

