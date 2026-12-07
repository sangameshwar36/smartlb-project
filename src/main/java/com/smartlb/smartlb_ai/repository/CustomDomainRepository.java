package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.CustomDomain;
import com.smartlb.smartlb_ai.enums.DomainStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CustomDomainRepository extends JpaRepository<CustomDomain, Long> {

    Optional<CustomDomain> findByDomain(String domain);

    Optional<CustomDomain> findByDomainAndStatus(String domain, DomainStatus status);

    List<CustomDomain> findByWebsiteId(Long websiteId);

    Page<CustomDomain> findByTenantId(Long tenantId, Pageable pageable);

    boolean existsByDomain(String domain);
}
