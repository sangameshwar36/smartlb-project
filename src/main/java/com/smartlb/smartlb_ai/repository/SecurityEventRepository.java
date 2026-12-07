package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.SecurityEvent;
import com.smartlb.smartlb_ai.enums.SecuritySeverity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface SecurityEventRepository extends JpaRepository<SecurityEvent, Long> {
    Page<SecurityEvent> findByResolvedFalse(Pageable pageable);

    Page<SecurityEvent> findBySeverity(SecuritySeverity severity, Pageable pageable);

    List<SecurityEvent> findByActorEmailAndTimestampAfter(String actorEmail, Instant timestamp);

    List<SecurityEvent> findBySourceIpAndTimestampAfter(String sourceIp, Instant timestamp);

    long countByResolvedFalse();

    long deleteByTimestampBefore(Instant cutoff);
}
