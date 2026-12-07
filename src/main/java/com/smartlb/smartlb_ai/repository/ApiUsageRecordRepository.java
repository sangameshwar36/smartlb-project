package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.ApiUsageRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface ApiUsageRecordRepository extends JpaRepository<ApiUsageRecord, Long> {
    List<ApiUsageRecord> findByTenantIdAndTimestampAfter(Long tenantId, Instant since);
    Page<ApiUsageRecord> findByTenantId(Long tenantId, Pageable pageable);
    List<ApiUsageRecord> findTop50ByTenantIdOrderByTimestampDesc(Long tenantId);
    long countByTenantIdAndTimestampAfter(Long tenantId, Instant since);
    long countByTenantIdAndRateLimitExceededTrueAndTimestampAfter(Long tenantId, Instant since);
    long deleteByTimestampBefore(Instant cutoff);
}

