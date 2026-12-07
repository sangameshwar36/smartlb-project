package com.smartlb.smartlb_ai.dto.dr;

import com.smartlb.smartlb_ai.enums.DrillStatus;
import lombok.Builder;

import java.time.Instant;

@Builder
public record RestoreDrillResponse(
    String restoreDrillUuid,
    String backupUuid,
    String targetSandboxEnv,
    DrillStatus status,
    Instant startedAt,
    Instant completedAt,
    Long durationMs,
    Integer verifiedTablesCount,
    boolean integrityChecksumMatch,
    String operator,
    String drillLog
) {}

