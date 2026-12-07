package com.smartlb.smartlb_ai.dto.security;

import com.smartlb.smartlb_ai.enums.MitigationActionType;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

@Builder
public record MitigationRequest(
    @NotNull(message = "Mitigation action type is required")
    MitigationActionType actionType,

    String targetIp,
    String targetSessionUuid,
    Long targetApiKeyId,
    String reason,
    Integer durationMinutes
) {}

