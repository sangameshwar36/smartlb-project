package com.smartlb.smartlb_ai.dto.dr;

import lombok.Builder;

import java.util.List;
import java.util.Map;

@Builder
public record InfrastructurePostureOverviewResponse(
    int activeReplicasCount,
    int totalDeploymentRegions,
    int healthyRegionsCount,
    long totalCompletedBackups,
    long verifiedBackupsCount,
    double averageMeasuredRtoSeconds,
    double averageMeasuredRpoSeconds,
    String primaryRegionId,
    String databaseStatus,
    String distributedStateStoreStatus,
    Map<String, String> clusterNodesStatus,
    List<String> activeResilienceNotices
) {}

