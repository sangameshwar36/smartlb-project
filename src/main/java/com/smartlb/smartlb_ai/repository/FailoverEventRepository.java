package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.FailoverEvent;
import com.smartlb.smartlb_ai.enums.FailoverStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FailoverEventRepository extends JpaRepository<FailoverEvent, Long> {
    Page<FailoverEvent> findAllByOrderByDetectedAtDesc(Pageable pageable);
    Page<FailoverEvent> findByTenantIdOrderByDetectedAtDesc(Long tenantId, Pageable pageable);
    List<FailoverEvent> findByStatus(FailoverStatus status);
    Optional<FailoverEvent> findFirstBySourceRegionIdAndStatusInOrderByDetectedAtDesc(
        String sourceRegionId, List<FailoverStatus> statuses
    );
    Optional<FailoverEvent> findFirstBySourceRegionIdOrderByDetectedAtDesc(String sourceRegionId);
    long countByStatus(FailoverStatus status);
}

