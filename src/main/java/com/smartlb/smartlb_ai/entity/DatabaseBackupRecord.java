package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.BackupStatus;
import com.smartlb.smartlb_ai.enums.BackupType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
    name = "database_backups",
    indexes = {
        @Index(name = "idx_backup_uuid", columnList = "backup_uuid"),
        @Index(name = "idx_backup_status", columnList = "status")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DatabaseBackupRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "backup_uuid", nullable = false, unique = true, length = 64)
    private String backupUuid;

    @Column(name = "backup_name", nullable = false, length = 150)
    private String backupName;

    @Enumerated(EnumType.STRING)
    @Column(name = "backup_type", nullable = false, length = 50)
    private BackupType backupType;

    @Column(name = "storage_uri", nullable = false, length = 500)
    private String storageUri;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "checksum_sha256", nullable = false, length = 128)
    private String checksumSha256;

    @Column(name = "encryption_algorithm", length = 50)
    private String encryptionAlgorithm; // e.g. "AES-256-GCM"

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private BackupStatus status;

    @Column(name = "retention_days", nullable = false)
    private int retentionDays;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "verified_by", length = 100)
    private String verifiedBy;

    @Column(name = "verification_notes", length = 1000)
    private String verificationNotes;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) createdAt = Instant.now();
    }
}

