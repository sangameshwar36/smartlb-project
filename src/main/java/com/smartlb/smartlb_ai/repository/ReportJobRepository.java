package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.ReportJob;
import com.smartlb.smartlb_ai.enums.ReportStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ReportJobRepository extends JpaRepository<ReportJob, Long> {
    Page<ReportJob> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);
    Optional<ReportJob> findByIdAndTenantId(Long id, Long tenantId);
    long countByTenantId(Long tenantId);
    long countByTenantIdAndStatus(Long tenantId, ReportStatus status);
}

