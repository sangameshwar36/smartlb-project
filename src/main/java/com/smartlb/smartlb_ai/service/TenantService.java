package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.dto.CreateTenantRequest;
import com.smartlb.smartlb_ai.dto.TenantResponse;
import com.smartlb.smartlb_ai.dto.UpdateTenantRequest;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantMembership;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.MembershipRole;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.enums.TenantStatus;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.TenantMembershipRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * Handles all tenant lifecycle operations.
 *
 * <p>Security invariants:
 * <ul>
 *   <li>Every operation loads the authenticated user from the Security context —
 *       never from a client-supplied user ID</li>
 *   <li>Tenant access is verified against the TenantMembership table</li>
 *   <li>A CUSTOMER cannot access another customer's tenant</li>
 *   <li>An ADMIN can access any tenant</li>
 *   <li>Customers cannot modify TenantStatus or other internal fields</li>
 * </ul>
 */
@Service
@Slf4j
public class TenantService {

    private final TenantRepository tenantRepository;
    private final TenantMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final org.springframework.beans.factory.ObjectProvider<com.smartlb.smartlb_ai.service.billing.SubscriptionLifecycleService> subscriptionLifecycleServiceProvider;

    public TenantService(
        TenantRepository tenantRepository,
        TenantMembershipRepository membershipRepository,
        UserRepository userRepository
    ) {
        this(tenantRepository, membershipRepository, userRepository, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public TenantService(
        TenantRepository tenantRepository,
        TenantMembershipRepository membershipRepository,
        UserRepository userRepository,
        org.springframework.beans.factory.ObjectProvider<com.smartlb.smartlb_ai.service.billing.SubscriptionLifecycleService> subscriptionLifecycleServiceProvider
    ) {
        this.tenantRepository = tenantRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
        this.subscriptionLifecycleServiceProvider = subscriptionLifecycleServiceProvider;
    }

    /**
     * Create a new tenant and assign the creator as OWNER.
     * Both the Tenant and the TenantMembership are saved in a single transaction.
     *
     * @param request tenant name and slug
     * @return the created tenant
     * @throws ConflictException if the slug is already taken
     */
    @Transactional
    public TenantResponse createTenant(CreateTenantRequest request) {
        User currentUser = getCurrentUser();

        String slug = request.slug().toLowerCase();
        if (tenantRepository.existsBySlug(slug)) {
            throw new ConflictException("A tenant with slug '" + slug + "' already exists.");
        }

        Tenant tenant = Tenant.builder()
            .name(request.name().strip())
            .slug(slug)
            .status(TenantStatus.ACTIVE)
            .build();

        tenant = tenantRepository.save(tenant);

        // Create ownership membership in the same transaction
        TenantMembership membership = TenantMembership.builder()
            .user(currentUser)
            .tenant(tenant)
            .membershipRole(MembershipRole.OWNER)
            .build();
        membershipRepository.save(membership);

        // Auto-enroll tenant in default subscription plan
        if (subscriptionLifecycleServiceProvider != null) {
            final Long tenantId = tenant.getId();
            subscriptionLifecycleServiceProvider.ifAvailable(service -> service.getOrCreateTenantSubscription(tenantId));
        }

        log.info("Tenant created: id={}, slug={}, ownerId={}", tenant.getId(), slug, currentUser.getId());
        return toTenantResponse(tenant);
    }

    /**
     * Return all tenants accessible to the currently authenticated user.
     *
     * @return list of accessible tenants
     */
    @Transactional(readOnly = true)
    public List<TenantResponse> getMyTenants() {
        User currentUser = getCurrentUser();

        // ADMINs can see all tenants
        if (currentUser.getRole() == Role.ADMIN) {
            return tenantRepository.findAll().stream()
                .map(this::toTenantResponse)
                .toList();
        }

        return membershipRepository.findTenantsByUser(currentUser).stream()
            .map(this::toTenantResponse)
            .toList();
    }

    /**
     * Return a specific tenant if the current user has access.
     *
     * @param tenantId the ID of the tenant to retrieve
     * @return tenant details
     * @throws ResourceNotFoundException if the tenant does not exist
     * @throws AccessDeniedException     if the current user is not a member
     */
    @Transactional(readOnly = true)
    public TenantResponse getTenantById(Long tenantId) {
        User currentUser = getCurrentUser();
        Tenant tenant = findTenantOrThrow(tenantId);
        assertAccess(currentUser, tenant);
        return toTenantResponse(tenant);
    }

    /**
     * Update mutable fields of a tenant.
     * Only the tenant owner or an ADMIN may update a tenant.
     *
     * @param tenantId the ID of the tenant to update
     * @param request  the fields to update
     * @return the updated tenant
     */
    @Transactional
    public TenantResponse updateTenant(Long tenantId, UpdateTenantRequest request) {
        User currentUser = getCurrentUser();
        Tenant tenant = findTenantOrThrow(tenantId);

        // Only ADMIN or OWNER of this tenant may update
        assertOwnerOrAdmin(currentUser, tenant);

        if (StringUtils.hasText(request.name())) {
            tenant.setName(request.name().strip());
        }

        tenant = tenantRepository.save(tenant);
        log.info("Tenant updated: id={}, by userId={}", tenantId, currentUser.getId());
        return toTenantResponse(tenant);
    }

    // -------- Private helpers --------

    /**
     * Verify that the current user can access the given tenant.
     * ADMINs bypass the membership check.
     *
     * @throws AccessDeniedException if the user has no membership and is not ADMIN
     */
    private void assertAccess(User user, Tenant tenant) {
        if (user.getRole() == Role.ADMIN) return;
        if (!membershipRepository.existsByUserAndTenant(user, tenant)) {
            throw new AccessDeniedException("You do not have access to this tenant.");
        }
    }

    /**
     * Verify that the current user is either ADMIN or OWNER of the tenant.
     *
     * @throws AccessDeniedException if neither condition is met
     */
    private void assertOwnerOrAdmin(User user, Tenant tenant) {
        if (user.getRole() == Role.ADMIN) return;
        membershipRepository.findByUserAndTenant(user, tenant)
            .filter(m -> m.getMembershipRole() == MembershipRole.OWNER)
            .orElseThrow(() -> new AccessDeniedException(
                "Only the tenant owner or an administrator can modify this tenant."
            ));
    }

    private Tenant findTenantOrThrow(Long tenantId) {
        return tenantRepository.findById(tenantId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Tenant not found with id: " + tenantId
            ));
    }

    /**
     * Load the authenticated user entity from the database.
     * Always uses the Security context — never trusts a client-supplied ID.
     */
    private User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String email = auth.getName();
        return userRepository.findByEmail(email)
            .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found: " + email));
    }

    private TenantResponse toTenantResponse(Tenant tenant) {
        return new TenantResponse(
            tenant.getId(),
            tenant.getName(),
            tenant.getSlug(),
            tenant.getStatus(),
            tenant.getCreatedAt(),
            tenant.getUpdatedAt()
        );
    }
}
