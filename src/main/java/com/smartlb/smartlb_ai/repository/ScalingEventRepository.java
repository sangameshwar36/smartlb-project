package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.ScalingEvent;
import com.smartlb.smartlb_ai.enums.ScalingOperationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ScalingEventRepository extends JpaRepository<ScalingEvent, Long> {
    Page<ScalingEvent> findByWebsiteIdOrderByCreatedAtDesc(Long websiteId, Pageable pageable);
    Page<ScalingEvent> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);
    Optional<ScalingEvent> findTopByWebsiteIdOrderByCreatedAtDesc(Long websiteId);
    long countByTenantIdAndStatus(Long tenantId, ScalingOperationStatus status);
}
