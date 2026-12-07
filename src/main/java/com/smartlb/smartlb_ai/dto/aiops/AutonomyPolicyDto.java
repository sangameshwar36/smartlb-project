package com.smartlb.smartlb_ai.dto.aiops;

import lombok.Builder;
import java.util.Set;

/**
 * Tenant-scoped autonomy policy configuration.
 */
@Builder
public record AutonomyPolicyDto(
    Long tenantId,
    AutonomyMode mode,
    int cooldownSeconds,
    int maxBlastRadiusPct,
    boolean autoRollbackOnFailure,
    Set<PlaybookType> allowedPlaybooks
) {}
