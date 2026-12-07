package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.HealthTransitionEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface HealthTransitionEventRepository extends JpaRepository<HealthTransitionEvent, Long> {

    List<HealthTransitionEvent> findByTenantIdAndTimestampBetweenOrderByTimestampDesc(
        Long tenantId, Instant start, Instant end, Pageable pageable
    );

    List<HealthTransitionEvent> findByTenantIdOrderByTimestampDesc(
        Long tenantId, Pageable pageable
    );

    List<HealthTransitionEvent> findByTenantIdAndWebsiteIdOrderByTimestampAsc(Long tenantId, Long websiteId);

    List<HealthTransitionEvent> findByTenantIdOrderByTimestampAsc(Long tenantId);
}
