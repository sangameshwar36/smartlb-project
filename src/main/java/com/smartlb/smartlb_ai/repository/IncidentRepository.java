package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.Incident;
import com.smartlb.smartlb_ai.enums.AnomalyCategory;
import com.smartlb.smartlb_ai.enums.IncidentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;

@Repository
public interface IncidentRepository extends JpaRepository<Incident, Long> {
    Page<Incident> findByWebsiteIdOrderByCreatedAtDesc(Long websiteId, Pageable pageable);
    Page<Incident> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);
    Optional<Incident> findByWebsiteIdAndBackendIdAndCategoryAndStatusIn(
        Long websiteId, Long backendId, AnomalyCategory category, Collection<IncidentStatus> statuses
    );
    long countByWebsiteIdAndStatus(Long websiteId, IncidentStatus status);
    long countByTenantIdAndStatus(Long tenantId, IncidentStatus status);
    long countByStatus(IncidentStatus status);
    java.util.List<Incident> findByTenantIdAndCreatedAtAfter(Long tenantId, java.time.Instant after);
}
