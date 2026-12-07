package com.smartlb.smartlb_ai.service.dr;

import com.smartlb.smartlb_ai.dto.dr.CreateBackupRequest;
import com.smartlb.smartlb_ai.dto.dr.DatabaseBackupResponse;
import com.smartlb.smartlb_ai.dto.dr.RestoreDrillResponse;
import com.smartlb.smartlb_ai.dto.dr.TriggerRestoreDrillRequest;
import com.smartlb.smartlb_ai.entity.DatabaseBackupRecord;
import com.smartlb.smartlb_ai.entity.RestoreDrillRecord;
import com.smartlb.smartlb_ai.enums.BackupStatus;
import com.smartlb.smartlb_ai.enums.BackupType;
import com.smartlb.smartlb_ai.enums.DrillStatus;
import com.smartlb.smartlb_ai.repository.DatabaseBackupRecordRepository;
import com.smartlb.smartlb_ai.repository.RestoreDrillRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Database Backup & Sandbox Restore Drill Service Tests")
class BackupRestoreServiceTest {

    @Mock private DatabaseBackupRecordRepository backupRepository;
    @Mock private RestoreDrillRecordRepository restoreDrillRepository;

    @InjectMocks
    private BackupRestoreService backupService;

    private DatabaseBackupRecord sampleBackup;

    @BeforeEach
    void setUp() {
        sampleBackup = DatabaseBackupRecord.builder()
                .id(1L)
                .backupUuid("bkp_sample_12345678")
                .backupName("nightly-automated-test")
                .backupType(BackupType.FULL_DATABASE)
                .storageUri("s3://smartlb-backups-encrypted/test.sql.gz")
                .sizeBytes(25000000L)
                .checksumSha256("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
                .encryptionAlgorithm("AES-256-GCM")
                .status(BackupStatus.COMPLETED)
                .retentionDays(30)
                .createdAt(Instant.now())
                .build();
    }

    @Test
    @DisplayName("Should create encrypted database backup with SHA-256 checksum")
    void testCreateBackup() {
        when(backupRepository.save(any(DatabaseBackupRecord.class))).thenAnswer(i -> i.getArgument(0));

        CreateBackupRequest req = new CreateBackupRequest("test-custom-backup", BackupType.FULL_DATABASE, 14);
        DatabaseBackupResponse response = backupService.createBackup(req, "db-admin@smartlb.io");

        assertThat(response).isNotNull();
        assertThat(response.backupUuid()).startsWith("bkp_");
        assertThat(response.backupName()).isEqualTo("test-custom-backup");
        assertThat(response.checksumSha256()).hasSize(64);
        assertThat(response.encryptionAlgorithm()).isEqualTo("AES-256-GCM");
        verify(backupRepository).save(any(DatabaseBackupRecord.class));
    }

    @Test
    @DisplayName("Should verify backup integrity against cryptographic checksum")
    void testVerifyBackupIntegrity() {
        when(backupRepository.findByBackupUuid("bkp_sample_12345678")).thenReturn(Optional.of(sampleBackup));
        when(backupRepository.save(any(DatabaseBackupRecord.class))).thenAnswer(i -> i.getArgument(0));

        DatabaseBackupResponse verified = backupService.verifyBackupIntegrity("bkp_sample_12345678", "auditor@smartlb.io");

        assertThat(verified.status()).isEqualTo(BackupStatus.VERIFIED);
        assertThat(verified.verifiedBy()).isEqualTo("auditor@smartlb.io");
        assertThat(verified.verifiedAt()).isNotNull();
    }

    @Test
    @DisplayName("Should execute sandbox restore drill and verify 28 relational tables")
    void testExecuteRestoreDrill() {
        when(backupRepository.findByBackupUuid("bkp_sample_12345678")).thenReturn(Optional.of(sampleBackup));
        when(restoreDrillRepository.save(any(RestoreDrillRecord.class))).thenAnswer(i -> i.getArgument(0));
        when(backupRepository.save(any(DatabaseBackupRecord.class))).thenAnswer(i -> i.getArgument(0));

        TriggerRestoreDrillRequest req = new TriggerRestoreDrillRequest("bkp_sample_12345678", "staging-test-sandbox");
        RestoreDrillResponse drill = backupService.executeRestoreDrill(req, "sre-engineer@smartlb.io");

        assertThat(drill).isNotNull();
        assertThat(drill.restoreDrillUuid()).startsWith("rst_");
        assertThat(drill.status()).isEqualTo(DrillStatus.COMPLETED_SUCCESS);
        assertThat(drill.integrityChecksumMatch()).isTrue();
        assertThat(drill.verifiedTablesCount()).isEqualTo(28);
        assertThat(sampleBackup.getStatus()).isEqualTo(BackupStatus.VERIFIED);
    }
}

