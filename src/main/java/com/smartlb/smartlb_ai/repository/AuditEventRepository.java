package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.AuditEvent;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {
    Optional<AuditEvent> findByEventId(String eventId);

    Page<AuditEvent> findByCategory(AuditCategory category, Pageable pageable);

    Page<AuditEvent> findByTenantId(Long tenantId, Pageable pageable);

    Page<AuditEvent> findByActorEmail(String actorEmail, Pageable pageable);

    Page<AuditEvent> findByTimestampBetween(Instant start, Instant end, Pageable pageable);

    List<AuditEvent> findTop50ByOrderByTimestampDesc();

    long deleteByTimestampBefore(Instant cutoff);
}
