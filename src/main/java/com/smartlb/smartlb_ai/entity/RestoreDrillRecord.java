package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.DrillStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
    name = "restore_drills",
    indexes = {
        @Index(name = "idx_restore_drill_uuid", columnList = "restore_drill_uuid"),
        @Index(name = "idx_restore_backup_uuid", columnList = "backup_uuid")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RestoreDrillRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "restore_drill_uuid", nullable = false, unique = true, length = 64)
    private String restoreDrillUuid;

    @Column(name = "backup_uuid", nullable = false, length = 64)
    private String backupUuid;

    @Column(name = "target_sandbox_env", nullable = false, length = 100)
    private String targetSandboxEnv; // e.g. "staging-isolated-recovery-sandbox"

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private DrillStatus status;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "verified_tables_count")
    private Integer verifiedTablesCount;

    @Column(name = "integrity_checksum_match", nullable = false)
    private boolean integrityChecksumMatch;

    @Column(name = "operator", nullable = false, length = 100)
    private String operator;

    @Column(name = "drill_log", length = 3000)
    private String drillLog;
}

