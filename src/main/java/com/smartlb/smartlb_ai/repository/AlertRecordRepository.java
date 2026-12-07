package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.AlertRecord;
import com.smartlb.smartlb_ai.enums.AlertSeverity;
import com.smartlb.smartlb_ai.enums.AlertStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface AlertRecordRepository extends JpaRepository<AlertRecord, Long> {
    Page<AlertRecord> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);
    Page<AlertRecord> findByTenantIdAndStatusOrderByCreatedAtDesc(Long tenantId, AlertStatus status, Pageable pageable);
    Page<AlertRecord> findByTenantIdAndStatusAndSeverityOrderByCreatedAtDesc(Long tenantId, AlertStatus status, AlertSeverity severity, Pageable pageable);
    Optional<AlertRecord> findByIdAndTenantId(Long id, Long tenantId);
    Optional<AlertRecord> findFirstByDeduplicationKeyAndStatusNotOrderByCreatedAtDesc(String deduplicationKey, AlertStatus status);
    Optional<AlertRecord> findFirstByDeduplicationKeyOrderByCreatedAtDesc(String deduplicationKey);
    long countByTenantIdAndStatus(Long tenantId, AlertStatus status);
    long countByStatus(AlertStatus status);
    long countByStatusIn(List<AlertStatus> statuses);
    List<AlertRecord> findByTenantIdAndStatusIn(Long tenantId, List<AlertStatus> statuses);
    List<AlertRecord> findByStatusIn(List<AlertStatus> statuses);
    List<AlertRecord> findByCreatedAtAfterOrderByCreatedAtDesc(Instant after);
}

