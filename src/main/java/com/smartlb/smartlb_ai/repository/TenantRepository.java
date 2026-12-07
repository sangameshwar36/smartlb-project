package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.Tenant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Repository for {@link Tenant} entities.
 */
public interface TenantRepository extends JpaRepository<Tenant, Long> {

    /**
     * Check whether a tenant with the given slug already exists.
     * Used to enforce slug uniqueness before persisting a new tenant.
     *
     * @param slug the tenant slug to check
     * @return true if a tenant with this slug exists
     */
    boolean existsBySlug(String slug);

    long countByStatus(com.smartlb.smartlb_ai.enums.TenantStatus status);

    /**
     * Find a tenant by its slug.
     *
     * @param slug the URL-safe identifier
     * @return an Optional containing the tenant, or empty if not found
     */
    Optional<Tenant> findBySlug(String slug);
}
