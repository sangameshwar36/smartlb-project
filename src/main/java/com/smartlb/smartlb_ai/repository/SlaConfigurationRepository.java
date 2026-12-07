package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.SlaConfiguration;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SlaConfigurationRepository extends JpaRepository<SlaConfiguration, Long> {
    List<SlaConfiguration> findByTenantId(Long tenantId);
    Page<SlaConfiguration> findByTenantId(Long tenantId, Pageable pageable);
    List<SlaConfiguration> findByTenantIdAndWebsiteId(Long tenantId, Long websiteId);
    List<SlaConfiguration> findByTenantIdAndEnabledTrue(Long tenantId);
    Optional<SlaConfiguration> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByTenantIdAndName(Long tenantId, String name);
    List<SlaConfiguration> findAllByEnabledTrue();
}

