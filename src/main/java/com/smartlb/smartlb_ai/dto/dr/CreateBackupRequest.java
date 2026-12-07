package com.smartlb.smartlb_ai.dto.dr;

import com.smartlb.smartlb_ai.enums.BackupType;
import lombok.Builder;

@Builder
public record CreateBackupRequest(
    String backupName,
    BackupType backupType,
    Integer retentionDays
) {}

