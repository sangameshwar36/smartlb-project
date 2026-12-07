package com.smartlb.smartlb_ai.dto.dr;

import com.smartlb.smartlb_ai.enums.BackupStatus;
import com.smartlb.smartlb_ai.enums.BackupType;
import lombok.Builder;

import java.time.Instant;

@Builder
public record DatabaseBackupResponse(
    String backupUuid,
    String backupName,
    BackupType backupType,
    String storageUri,
    long sizeBytes,
    String checksumSha256,
    String encryptionAlgorithm,
    BackupStatus status,
    int retentionDays,
    Instant createdAt,
    Instant verifiedAt,
    String verifiedBy,
    String verificationNotes
) {}

