package com.smartlb.smartlb_ai.dto.dr;

import com.smartlb.smartlb_ai.enums.DisasterScenarioType;
import com.smartlb.smartlb_ai.enums.DrillStatus;
import lombok.Builder;

import java.time.Instant;

@Builder
public record DisasterRecoveryDrillResponse(
    String drillUuid,
    DisasterScenarioType scenarioType,
    DrillStatus status,
    String initiatedBy,
    Instant startedAt,
    Instant completedAt,
    Long measuredRtoSeconds,
    Long measuredRpoSeconds,
    long targetRtoSeconds,
    long targetRpoSeconds,
    Boolean rtoMet,
    Boolean rpoMet,
    String executionLog,
    String verificationNotes
) {}

