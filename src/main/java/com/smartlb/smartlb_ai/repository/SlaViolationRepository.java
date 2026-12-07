package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.SlaViolation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface SlaViolationRepository extends JpaRepository<SlaViolation, Long> {
    Page<SlaViolation> findBySlaConfigIdOrderByCreatedAtDesc(Long slaConfigId, Pageable pageable);
    List<SlaViolation> findBySlaConfigIdOrderByCreatedAtDesc(Long slaConfigId);
    Page<SlaViolation> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);
    List<SlaViolation> findByTenantIdAndCreatedAtBetweenOrderByCreatedAtDesc(Long tenantId, Instant start, Instant end);
    long countByTenantIdAndCreatedAtAfter(Long tenantId, Instant after);
}

