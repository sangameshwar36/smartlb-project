package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.RecoveryExecution;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RecoveryExecutionRepository extends JpaRepository<RecoveryExecution, Long> {
    Page<RecoveryExecution> findByWebsiteIdOrderByStartedAtDesc(Long websiteId, Pageable pageable);
    Page<RecoveryExecution> findByTenantIdOrderByStartedAtDesc(Long tenantId, Pageable pageable);
    List<RecoveryExecution> findTop10ByWebsiteIdOrderByStartedAtDesc(Long websiteId);
}
