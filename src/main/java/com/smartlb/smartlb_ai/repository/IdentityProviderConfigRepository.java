package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.IdentityProviderConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface IdentityProviderConfigRepository extends JpaRepository<IdentityProviderConfig, Long> {

    Optional<IdentityProviderConfig> findByTenantId(Long tenantId);

    Optional<IdentityProviderConfig> findByCorporateEmailDomainAndEnabledTrue(String domain);

    boolean existsByCorporateEmailDomainAndTenantIdNot(String corporateEmailDomain, Long tenantId);
}
