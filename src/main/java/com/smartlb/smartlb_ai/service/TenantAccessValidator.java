package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.RoutingPolicy;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantMembership;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.MembershipRole;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.*;
import com.smartlb.smartlb_ai.security.ApiKeyPrincipal;
import com.smartlb.smartlb_ai.service.governance.SecurityMonitoringService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Centralized, reusable tenant access validation component.
 *
 * <p>Enforces strict multi-tenant isolation across all domain levels:
 * <ol>
 *   <li>Identifies authenticated user from Spring Security context</li>
 *   <li>Verifies user membership in the requested tenant (bypassed for ADMIN)</li>
 *   <li>Verifies that the website belongs to that specific tenant</li>
 *   <li>Verifies that the backend server / routing policy belongs to that specific website</li>
 * </ol>
 */
@Service
@Slf4j
public class TenantAccessValidator {

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final TenantMembershipRepository membershipRepository;
    private final WebsiteRepository websiteRepository;
    private final BackendServerRepository backendServerRepository;
    private final RoutingPolicyRepository routingPolicyRepository;
    private final SecurityMonitoringService securityMonitoringService;

    @Autowired
    public TenantAccessValidator(
        UserRepository userRepository,
        TenantRepository tenantRepository,
        TenantMembershipRepository membershipRepository,
        WebsiteRepository websiteRepository,
        BackendServerRepository backendServerRepository,
        RoutingPolicyRepository routingPolicyRepository,
        @Autowired(required = false) SecurityMonitoringService securityMonitoringService
    ) {
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
        this.membershipRepository = membershipRepository;
        this.websiteRepository = websiteRepository;
        this.backendServerRepository = backendServerRepository;
        this.routingPolicyRepository = routingPolicyRepository;
        this.securityMonitoringService = securityMonitoringService;
    }

    public TenantAccessValidator(
        UserRepository userRepository,
        TenantRepository tenantRepository,
        TenantMembershipRepository membershipRepository,
        WebsiteRepository websiteRepository,
        BackendServerRepository backendServerRepository,
        RoutingPolicyRepository routingPolicyRepository
    ) {
        this(userRepository, tenantRepository, membershipRepository, websiteRepository, backendServerRepository, routingPolicyRepository, null);
    }

    /**
     * Resolves the current authenticated user entity from the security context.
     */
    @Transactional(readOnly = true)
    public User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null) {
            throw new AccessDeniedException("User is not authenticated.");
        }
        if (auth.getPrincipal() instanceof ApiKeyPrincipal apiKeyPrincipal) {
            return userRepository.findById(apiKeyPrincipal.userId())
                .orElseThrow(() -> new ResourceNotFoundException("API key user not found: " + apiKeyPrincipal.userId()));
        }
        String email = auth.getName();
        return userRepository.findByEmail(email)
            .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found: " + email));
    }

    /**
     * Verifies that the current user has access to the specified tenant.
     *
     * @param tenantId target tenant ID
     * @return the verified Tenant entity
     * @throws ResourceNotFoundException if the tenant does not exist
     * @throws AccessDeniedException     if the user does not have permission
     */
    @Transactional(readOnly = true)
    public Tenant verifyAndGetTenant(Long tenantId) {
        User user = getCurrentUser();
        Tenant tenant = tenantRepository.findById(tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Tenant not found with id: " + tenantId));

        if (user.getRole() != Role.ADMIN && !membershipRepository.existsByUserAndTenant(user, tenant)) {
            log.warn("Security violation: user id={} attempted unauthorized access to tenant id={}", user.getId(), tenantId);
            if (securityMonitoringService != null) {
                securityMonitoringService.recordCrossTenantViolation(
                    user.getEmail(),
                    tenantId,
                    null,
                    "/tenants/" + tenantId
                );
            }
            throw new AccessDeniedException("You do not have access to this tenant.");
        }

        return tenant;
    }

    @Transactional(readOnly = true)
    public void verifyTenantAccess(Long tenantId) {
        verifyAndGetTenant(tenantId);
    }

    /**
     * Verifies tenant access and confirms that the website belongs to that tenant.
     *
     * @param tenantId target tenant ID
     * @param websiteId target website ID
     * @return the verified Website entity
     */
    @Transactional(readOnly = true)
    public Website verifyAndGetWebsite(Long tenantId, Long websiteId) {
        Tenant tenant = verifyAndGetTenant(tenantId);
        return websiteRepository.findByIdAndTenant(websiteId, tenant)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Website not found with id: " + websiteId + " for tenant: " + tenantId
            ));
    }

    /**
     * Verifies tenant access, website ownership, and backend server association.
     *
     * @param tenantId target tenant ID
     * @param websiteId target website ID
     * @param serverId target server ID
     * @return the verified BackendServer entity
     */
    @Transactional(readOnly = true)
    public BackendServer verifyAndGetServer(Long tenantId, Long websiteId, Long serverId) {
        Website website = verifyAndGetWebsite(tenantId, websiteId);
        return backendServerRepository.findByIdAndWebsite(serverId, website)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Backend server not found with id: " + serverId + " for website: " + websiteId
            ));
    }

    /**
     * Verifies tenant access, website ownership, and routing policy association.
     *
     * @param tenantId target tenant ID
     * @param websiteId target website ID
     * @return the verified RoutingPolicy entity
     */
    @Transactional(readOnly = true)
    public RoutingPolicy verifyAndGetRoutingPolicy(Long tenantId, Long websiteId) {
        Website website = verifyAndGetWebsite(tenantId, websiteId);
        return routingPolicyRepository.findByWebsite(website)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Routing policy not configured for website: " + websiteId
            ));
    }

    /**
     * Resolves and verifies a tenant ID. If null, resolves the authenticated user's first tenant.
     */
    @Transactional(readOnly = true)
    public Long resolveTenantId(Long tenantId) {
        if (tenantId != null) {
            verifyAndGetTenant(tenantId);
            return tenantId;
        }
        User user = getCurrentUser();
        List<Tenant> tenants = membershipRepository.findTenantsByUser(user);
        if (tenants.isEmpty()) {
            if (user.getRole() == Role.ADMIN) {
                return tenantRepository.findAll().stream().findFirst().map(Tenant::getId).orElse(1L);
            }
            throw new AccessDeniedException("User has no associated tenants.");
        }
        return tenants.get(0).getId();
    }

    /**
     * Checks if the currently authenticated user has the platform-wide ADMIN role.
     */
    public boolean isGlobalAdmin() {
        try {
            User user = getCurrentUser();
            return user != null && user.getRole() == Role.ADMIN;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Verifies if the authenticated user has a specific granular permission scope within the tenant.
     * Platform ADMINs and Tenant OWNERs implicitly hold all permissions.
     * Active memberships with CustomRoles are checked against the role's assigned permissions.
     *
     * @param tenantId target tenant ID
     * @param permission permission string (e.g., "websites:write", "iam:manage")
     * @return true if permitted, false otherwise
     */
    @Transactional(readOnly = true)
    public boolean hasPermission(Long tenantId, String permission) {
        if (tenantId == null) {
            return false;
        }
        try {
            User user = getCurrentUser();
            if (user.getRole() == Role.ADMIN) {
                return true;
            }
            Tenant tenant = tenantRepository.findById(tenantId).orElse(null);
            if (tenant == null) {
                return false;
            }
            java.util.Optional<TenantMembership> membershipOpt = membershipRepository.findByUserAndTenant(user, tenant);
            if (membershipOpt.isEmpty()) {
                return false;
            }
            TenantMembership membership = membershipOpt.get();
            if (!membership.isActive()) {
                log.warn("User {} has inactive membership in tenant {}", user.getEmail(), tenantId);
                return false;
            }
            if (membership.getMembershipRole() == MembershipRole.OWNER) {
                return true;
            }
            if (membership.getCustomRole() != null && membership.getCustomRole().getPermissions() != null) {
                return membership.getCustomRole().getPermissions().contains(permission);
            }
            return false;
        } catch (Exception e) {
            log.warn("Permission check failed for tenantId={}, permission={}: {}", tenantId, permission, e.getMessage());
            return false;
        }
    }

    /**
     * Enforces that the current authenticated user has a specific permission scope within the tenant.
     * Throws AccessDeniedException if not authorized.
     */
    @Transactional(readOnly = true)
    public void verifyPermission(Long tenantId, String permission) {
        verifyTenantAccess(tenantId);
        if (!hasPermission(tenantId, permission)) {
            throw new AccessDeniedException("User lacks required permission '" + permission + "' for tenant " + tenantId);
        }
    }
}
