package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.SecurityIncident;
import com.smartlb.smartlb_ai.enums.SecurityIncidentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface SecurityIncidentRepository extends JpaRepository<SecurityIncident, Long> {
    Optional<SecurityIncident> findByIncidentNumber(String incidentNumber);

    Page<SecurityIncident> findByStatus(SecurityIncidentStatus status, Pageable pageable);

    List<SecurityIncident> findByStatusNot(SecurityIncidentStatus status);

    long countByStatus(SecurityIncidentStatus status);

    long deleteByStatusAndResolvedAtBefore(SecurityIncidentStatus status, Instant cutoff);
}
