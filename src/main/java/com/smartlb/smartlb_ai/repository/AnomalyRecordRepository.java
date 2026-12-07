package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.AnomalyRecord;
import com.smartlb.smartlb_ai.enums.AnomalyCategory;
import com.smartlb.smartlb_ai.enums.AnomalySeverity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface AnomalyRecordRepository extends JpaRepository<AnomalyRecord, Long> {
    Page<AnomalyRecord> findByWebsiteIdOrderByDetectedAtDesc(Long websiteId, Pageable pageable);
    Page<AnomalyRecord> findByTenantIdOrderByDetectedAtDesc(Long tenantId, Pageable pageable);
    long countByWebsiteIdAndSeverity(Long websiteId, AnomalySeverity severity);
    long countByTenantIdAndSeverity(Long tenantId, AnomalySeverity severity);
    long countByWebsiteIdAndCategory(Long websiteId, AnomalyCategory category);
    List<AnomalyRecord> findByWebsiteIdAndDetectedAtAfter(Long websiteId, Instant after);
    List<AnomalyRecord> findByTenantIdAndDetectedAtAfter(Long tenantId, Instant after);
}
