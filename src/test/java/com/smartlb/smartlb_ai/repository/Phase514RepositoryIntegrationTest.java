package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.DatabaseBackupRecord;
import com.smartlb.smartlb_ai.entity.DisasterRecoveryDrill;
import com.smartlb.smartlb_ai.entity.DisasterScenario;
import com.smartlb.smartlb_ai.entity.RestoreDrillRecord;
import com.smartlb.smartlb_ai.enums.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@DisplayName("Phase 5.14 Disaster Recovery Repositories Integration Tests")
class Phase514RepositoryIntegrationTest {

    @Autowired private DisasterScenarioRepository scenarioRepository;
    @Autowired private DisasterRecoveryDrillRepository drillRepository;
    @Autowired private DatabaseBackupRecordRepository backupRepository;
    @Autowired private RestoreDrillRecordRepository restoreDrillRepository;

    @Test
    @DisplayName("DisasterScenarioRepository persists and finds by scenarioCode")
    void testDisasterScenarioRepository() {
        DisasterScenario scenario = DisasterScenario.builder()
                .scenarioCode("DR-SCENARIO-999")
                .title("Test Cluster Failure")
                .scenarioType(DisasterScenarioType.APPLICATION_CLUSTER_CRASH)
                .severity(ThreatSeverity.HIGH)
                .targetRtoSeconds(60L)
                .targetRpoSeconds(0L)
                .detectionMethod("Probe alert")
                .recoveryProcedureRunbook("Restart pods")
                .active(true)
                .build();

        scenarioRepository.save(scenario);

        Optional<DisasterScenario> found = scenarioRepository.findByScenarioCode("DR-SCENARIO-999");
        assertThat(found).isPresent();
        assertThat(found.get().getTargetRtoSeconds()).isEqualTo(60L);
    }

    @Test
    @DisplayName("DisasterRecoveryDrillRepository persists and queries by drillUuid")
    void testDisasterRecoveryDrillRepository() {
        DisasterRecoveryDrill drill = DisasterRecoveryDrill.builder()
                .drillUuid("drill_test_999")
                .scenarioType(DisasterScenarioType.DATABASE_PRIMARY_FAILURE)
                .status(DrillStatus.COMPLETED_SUCCESS)
                .initiatedBy("lead-sre")
                .startedAt(Instant.now().minusSeconds(100))
                .completedAt(Instant.now())
                .measuredRtoSeconds(40L)
                .measuredRpoSeconds(5L)
                .targetRtoSeconds(120L)
                .targetRpoSeconds(15L)
                .rtoMet(true)
                .rpoMet(true)
                .build();

        drillRepository.save(drill);

        Optional<DisasterRecoveryDrill> found = drillRepository.findByDrillUuid("drill_test_999");
        assertThat(found).isPresent();
        assertThat(found.get().getMeasuredRtoSeconds()).isEqualTo(40L);
    }

    @Test
    @DisplayName("DatabaseBackupRecordRepository persists and filters by status")
    void testDatabaseBackupRecordRepository() {
        DatabaseBackupRecord backup = DatabaseBackupRecord.builder()
                .backupUuid("bkp_test_111")
                .backupName("test-db-backup")
                .backupType(BackupType.FULL_DATABASE)
                .storageUri("s3://bucket/test.sql.gz")
                .sizeBytes(20000000L)
                .checksumSha256("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
                .status(BackupStatus.VERIFIED)
                .retentionDays(30)
                .createdAt(Instant.now())
                .build();

        backupRepository.save(backup);

        long verifiedCount = backupRepository.countByStatus(BackupStatus.VERIFIED);
        assertThat(verifiedCount).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("RestoreDrillRecordRepository persists and locates by restoreDrillUuid")
    void testRestoreDrillRecordRepository() {
        RestoreDrillRecord restore = RestoreDrillRecord.builder()
                .restoreDrillUuid("rst_test_777")
                .backupUuid("bkp_test_111")
                .targetSandboxEnv("staging-sandbox")
                .status(DrillStatus.COMPLETED_SUCCESS)
                .startedAt(Instant.now().minusSeconds(50))
                .completedAt(Instant.now())
                .durationMs(2200L)
                .verifiedTablesCount(28)
                .integrityChecksumMatch(true)
                .operator("admin")
                .build();

        restoreDrillRepository.save(restore);

        Optional<RestoreDrillRecord> found = restoreDrillRepository.findByRestoreDrillUuid("rst_test_777");
        assertThat(found).isPresent();
        assertThat(found.get().getVerifiedTablesCount()).isEqualTo(28);
    }
}

