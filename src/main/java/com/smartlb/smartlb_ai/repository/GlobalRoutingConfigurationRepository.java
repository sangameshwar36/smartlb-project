package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.GlobalRoutingConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface GlobalRoutingConfigurationRepository extends JpaRepository<GlobalRoutingConfiguration, Long> {
    Optional<GlobalRoutingConfiguration> findByWebsiteId(Long websiteId);
    Optional<GlobalRoutingConfiguration> findByTenantId(Long tenantId);
    Optional<GlobalRoutingConfiguration> findFirstByWebsiteIdIsNull();
}

