package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.DatabaseBackupRecord;
import com.smartlb.smartlb_ai.enums.BackupStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface DatabaseBackupRecordRepository extends JpaRepository<DatabaseBackupRecord, Long> {
    Optional<DatabaseBackupRecord> findByBackupUuid(String backupUuid);
    List<DatabaseBackupRecord> findTop20ByOrderByCreatedAtDesc();
    List<DatabaseBackupRecord> findByStatus(BackupStatus status);
    long countByStatus(BackupStatus status);
    List<DatabaseBackupRecord> findByCreatedAtBefore(Instant cutoff);
}

