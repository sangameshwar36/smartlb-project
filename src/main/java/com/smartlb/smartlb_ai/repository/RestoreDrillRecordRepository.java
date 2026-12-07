package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.RestoreDrillRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RestoreDrillRecordRepository extends JpaRepository<RestoreDrillRecord, Long> {
    Optional<RestoreDrillRecord> findByRestoreDrillUuid(String restoreDrillUuid);
    List<RestoreDrillRecord> findTop20ByOrderByStartedAtDesc();
    List<RestoreDrillRecord> findByBackupUuid(String backupUuid);
}

