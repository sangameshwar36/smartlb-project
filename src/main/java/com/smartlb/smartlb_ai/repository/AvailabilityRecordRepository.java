package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.AvailabilityRecord;
import com.smartlb.smartlb_ai.enums.PeriodType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface AvailabilityRecordRepository extends JpaRepository<AvailabilityRecord, Long> {
    List<AvailabilityRecord> findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(Long tenantId, Instant start, Instant end);
    List<AvailabilityRecord> findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(Long tenantId, Long websiteId, Instant start, Instant end);
    Page<AvailabilityRecord> findByTenantIdAndPeriodTypeOrderByWindowStartDesc(Long tenantId, PeriodType periodType, Pageable pageable);
}

