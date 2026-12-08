package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.dto.CreateTenantRequest;
import com.smartlb.smartlb_ai.dto.TenantResponse;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for {@link TenantService} — tenant isolation and access control.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TenantService Unit Tests")
class TenantServiceTest {

    @Mock private TenantRepository tenantRepository;
    @Mock private TenantMembershipRepository membershipRepository;
    @Mock private UserRepository userRepository;
    @Mock private org.springframework.beans.factory.ObjectProvider<com.smartlb.smartlb_ai.service.billing.SubscriptionLifecycleService> subscriptionLifecycleServiceProvider;

    @InjectMocks
    private TenantService tenantService;

    private User customerUser;
    private User anotherCustomer;
    private User adminUser;
    private Tenant tenant;

    /**
     * Tests here put an authentication on the thread's SecurityContext.
     * Clear it so it cannot leak into later tests on the same thread
     * (MockMvc would otherwise treat their requests as authenticated).
     */
    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @BeforeEach
    void setUp() {
        customerUser = User.builder()
            .id(1L).fullName("Alice").email("alice@test.com")
            .passwordHash("hash").role(Role.CUSTOMER).enabled(true)
            .createdAt(Instant.now()).updatedAt(Instant.now()).build();

        anotherCustomer = User.builder()
            .id(2L).fullName("Bob").email("bob@test.com")
            .passwordHash("hash").role(Role.CUSTOMER).enabled(true)
            .createdAt(Instant.now()).updatedAt(Instant.now()).build();

        adminUser = User.builder()
            .id(3L).fullName("Admin").email("admin@test.com")
            .passwordHash("hash").role(Role.ADMIN).enabled(true)
            .createdAt(Instant.now()).updatedAt(Instant.now()).build();

        tenant = Tenant.builder()
            .id(10L).name("Alice Corp").slug("alice-corp")
            .status(TenantStatus.ACTIVE)
            .createdAt(Instant.now()).updatedAt(Instant.now()).build();
    }

    private void setSecurityContext(User user) {
        var auth = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    // ===== Create Tenant =====

    @Test
    @DisplayName("Authenticated user can create a tenant and becomes OWNER")
    void createTenant_success() {
        setSecurityContext(customerUser);
        when(userRepository.findByEmail("alice@test.com")).thenReturn(Optional.of(customerUser));
        when(tenantRepository.existsBySlug("alice-corp")).thenReturn(false);
        when(tenantRepository.save(any())).thenReturn(tenant);
        when(membershipRepository.save(any())).thenReturn(new TenantMembership());

        TenantResponse response = tenantService.createTenant(new CreateTenantRequest("Alice Corp", "alice-corp"));

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.slug()).isEqualTo("alice-corp");

        // Verify membership was created
        verify(membershipRepository).save(argThat(m ->
            m.getMembershipRole() == MembershipRole.OWNER &&
            m.getUser().equals(customerUser)
        ));
    }

    @Test
    @DisplayName("Duplicate slug is rejected with ConflictException")
    void createTenant_duplicateSlug_throwsConflict() {
        setSecurityContext(customerUser);
        when(userRepository.findByEmail("alice@test.com")).thenReturn(Optional.of(customerUser));
        when(tenantRepository.existsBySlug("alice-corp")).thenReturn(true);

        assertThatThrownBy(() ->
            tenantService.createTenant(new CreateTenantRequest("Alice Corp", "alice-corp"))
        ).isInstanceOf(ConflictException.class);

        verify(tenantRepository, never()).save(any());
    }

    // ===== Tenant Access Isolation =====

    @Test
    @DisplayName("Member can access their own tenant")
    void getTenantById_memberCanAccess() {
        setSecurityContext(customerUser);
        when(userRepository.findByEmail("alice@test.com")).thenReturn(Optional.of(customerUser));
        when(tenantRepository.findById(10L)).thenReturn(Optional.of(tenant));
        when(membershipRepository.existsByUserAndTenant(customerUser, tenant)).thenReturn(true);

        TenantResponse response = tenantService.getTenantById(10L);
        assertThat(response.id()).isEqualTo(10L);
    }

    @Test
    @DisplayName("Non-member CUSTOMER cannot access another user's tenant — throws AccessDeniedException")
    void getTenantById_nonMember_throwsAccessDenied() {
        setSecurityContext(anotherCustomer);
        when(userRepository.findByEmail("bob@test.com")).thenReturn(Optional.of(anotherCustomer));
        when(tenantRepository.findById(10L)).thenReturn(Optional.of(tenant));
        when(membershipRepository.existsByUserAndTenant(anotherCustomer, tenant)).thenReturn(false);

        assertThatThrownBy(() -> tenantService.getTenantById(10L))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("ADMIN can access any tenant regardless of membership")
    void getTenantById_adminCanAccessAnyTenant() {
        setSecurityContext(adminUser);
        when(userRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(adminUser));
        when(tenantRepository.findById(10L)).thenReturn(Optional.of(tenant));

        TenantResponse response = tenantService.getTenantById(10L);
        assertThat(response.id()).isEqualTo(10L);

        // Admin bypasses membership check
        verify(membershipRepository, never()).existsByUserAndTenant(any(), any());
    }

    @Test
    @DisplayName("Accessing a nonexistent tenant throws ResourceNotFoundException")
    void getTenantById_notFound_throwsResourceNotFound() {
        setSecurityContext(customerUser);
        when(userRepository.findByEmail("alice@test.com")).thenReturn(Optional.of(customerUser));
        when(tenantRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tenantService.getTenantById(999L))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    // ===== Get My Tenants =====

    @Test
    @DisplayName("CUSTOMER sees only their own tenants")
    void getMyTenants_customer_seesOnlyOwn() {
        setSecurityContext(customerUser);
        when(userRepository.findByEmail("alice@test.com")).thenReturn(Optional.of(customerUser));
        when(membershipRepository.findTenantsByUser(customerUser)).thenReturn(List.of(tenant));

        List<TenantResponse> result = tenantService.getMyTenants();
        assertThat(result).hasSize(1);
        assertThat(result.get(0).id()).isEqualTo(10L);
    }

    @Test
    @DisplayName("ADMIN sees all tenants")
    void getMyTenants_admin_seesAll() {
        setSecurityContext(adminUser);
        when(userRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(adminUser));
        when(tenantRepository.findAll()).thenReturn(List.of(tenant,
            Tenant.builder().id(20L).name("Bob Corp").slug("bob-corp")
                .status(TenantStatus.ACTIVE).createdAt(Instant.now()).updatedAt(Instant.now()).build()
        ));

        List<TenantResponse> result = tenantService.getMyTenants();
        assertThat(result).hasSize(2);
    }
}
