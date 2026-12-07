package com.smartlb.smartlb_ai.dto.dr;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

@Builder
public record TriggerRestoreDrillRequest(
    @NotBlank(message = "Backup UUID is required")
    String backupUuid,

    String targetSandboxEnv
) {}

