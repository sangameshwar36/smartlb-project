package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.ScimToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ScimTokenRepository extends JpaRepository<ScimToken, Long> {

    List<ScimToken> findByTenantId(Long tenantId);

    Optional<ScimToken> findByIdAndTenantId(Long id, Long tenantId);

    Optional<ScimToken> findByTokenHash(String tokenHash);

    Optional<ScimToken> findByTokenHashAndActiveTrue(String tokenHash);
}
