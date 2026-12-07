package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.ApiKey;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {
    Optional<ApiKey> findByKeyHash(String keyHash);
    Page<ApiKey> findByTenantId(Long tenantId, Pageable pageable);
    List<ApiKey> findByTenantIdAndRevokedFalse(Long tenantId);
    Optional<ApiKey> findByIdAndTenantId(Long id, Long tenantId);
    long countByTenantIdAndRevokedFalse(Long tenantId);
}

