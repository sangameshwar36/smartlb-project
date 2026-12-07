package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WebsiteRepository extends JpaRepository<Website, Long> {

    Page<Website> findByTenant(Tenant tenant, Pageable pageable);

    List<Website> findByTenant(Tenant tenant);

    List<Website> findByTenantId(Long tenantId);

    Optional<Website> findByIdAndTenant(Long id, Tenant tenant);

    Optional<Website> findByDomain(String domain);

    boolean existsByDomain(String domain);

    boolean existsByDomainAndIdNot(String domain, Long id);

    long countByTenant(Tenant tenant);

    long countByTenantId(Long tenantId);
}
