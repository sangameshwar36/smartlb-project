package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantMembership;
import com.smartlb.smartlb_ai.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Repository for {@link TenantMembership} entities.
 */
public interface TenantMembershipRepository extends JpaRepository<TenantMembership, Long> {

    /**
     * Retrieve all tenants accessible to a specific user.
     * Used by the "get my tenants" endpoint.
     *
     * @param user the authenticated user
     * @return list of tenants the user is a member of
     */
    @Query("SELECT tm.tenant FROM TenantMembership tm WHERE tm.user = :user")
    List<Tenant> findTenantsByUser(@Param("user") User user);

    /**
     * Check if a user is a member of a specific tenant.
     * Used for tenant-scoped authorization checks.
     *
     * @param user   the user to check
     * @param tenant the tenant to check
     * @return true if the user is a member of the tenant
     */
    boolean existsByUserAndTenant(User user, Tenant tenant);

    /**
     * Find the membership record for a specific user/tenant pair.
     *
     * @param user   the user
     * @param tenant the tenant
     * @return the membership record, or empty if no membership exists
     */
    Optional<TenantMembership> findByUserAndTenant(User user, Tenant tenant);

    /**
     * Retrieve all memberships for a specific tenant.
     *
     * @param tenant the tenant
     * @return list of memberships
     */
    List<TenantMembership> findByTenant(Tenant tenant);

    /**
     * Find membership for a specific user email within a tenant.
     */
    Optional<TenantMembership> findByTenantAndUser_Email(Tenant tenant, String email);
}
