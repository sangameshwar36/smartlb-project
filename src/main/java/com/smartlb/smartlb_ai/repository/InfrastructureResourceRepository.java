package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.InfrastructureResource;
import com.smartlb.smartlb_ai.enums.ResourceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InfrastructureResourceRepository extends JpaRepository<InfrastructureResource, Long> {
    Optional<InfrastructureResource> findByResourceUuid(String resourceUuid);
    List<InfrastructureResource> findByTenantId(Long tenantId);
    Page<InfrastructureResource> findByTenantId(Long tenantId, Pageable pageable);
    List<InfrastructureResource> findByWebsiteId(Long websiteId);
    List<InfrastructureResource> findByRegion(String region);
    List<InfrastructureResource> findByStatus(ResourceStatus status);
    List<InfrastructureResource> findByTenantIdAndStatus(Long tenantId, ResourceStatus status);
    long countByTenantId(Long tenantId);
    long countByStatus(ResourceStatus status);
}

