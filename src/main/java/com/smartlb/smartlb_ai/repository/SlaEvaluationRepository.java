package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.SlaEvaluation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface SlaEvaluationRepository extends JpaRepository<SlaEvaluation, Long> {
    Page<SlaEvaluation> findBySlaConfigIdOrderByEvaluatedAtDesc(Long slaConfigId, Pageable pageable);
    List<SlaEvaluation> findBySlaConfigIdOrderByEvaluatedAtDesc(Long slaConfigId);
    Optional<SlaEvaluation> findFirstBySlaConfigIdOrderByEvaluatedAtDesc(Long slaConfigId);
    Page<SlaEvaluation> findByTenantIdOrderByEvaluatedAtDesc(Long tenantId, Pageable pageable);
    List<SlaEvaluation> findByTenantIdAndEvaluatedAtBetween(Long tenantId, Instant start, Instant end);
}

