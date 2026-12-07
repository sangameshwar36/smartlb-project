package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BackendServerRepository extends JpaRepository<BackendServer, Long> {

    Page<BackendServer> findByWebsite(Website website, Pageable pageable);

    List<BackendServer> findByWebsite(Website website);

    List<BackendServer> findByWebsiteId(Long websiteId);

    List<BackendServer> findByWebsiteAndEnabledTrue(Website website);

    List<BackendServer> findByEnabledTrue();
 
    @org.springframework.data.jpa.repository.Query(
        "SELECT s FROM BackendServer s JOIN FETCH s.website w JOIN FETCH w.tenant WHERE s.enabled = true"
    )
    List<BackendServer> findByEnabledTrueWithWebsiteAndTenant();
 
    @org.springframework.data.jpa.repository.Query(
        "SELECT s FROM BackendServer s JOIN FETCH s.website w JOIN FETCH w.tenant WHERE s.id = :id"
    )
    Optional<BackendServer> findByIdWithWebsiteAndTenant(@org.springframework.data.repository.query.Param("id") Long id);

    Optional<BackendServer> findByIdAndWebsite(Long id, Website website);

    boolean existsByWebsiteAndHostAndPort(Website website, String host, int port);

    boolean existsByWebsiteAndHostAndPortAndIdNot(Website website, String host, int port, Long id);

    long countByWebsite(Website website);

    long countByWebsiteId(Long websiteId);

    long countByWebsiteAndEnabledTrue(Website website);

    List<BackendServer> findByWebsite_Tenant(Tenant tenant);

    long countByWebsite_Tenant(Tenant tenant);

    @org.springframework.data.jpa.repository.Query("SELECT COUNT(s) FROM BackendServer s WHERE s.website.tenant.id = :tenantId")
    long countByTenantId(@org.springframework.data.repository.query.Param("tenantId") Long tenantId);

    long countByWebsite_TenantAndEnabledTrue(Tenant tenant);
}
