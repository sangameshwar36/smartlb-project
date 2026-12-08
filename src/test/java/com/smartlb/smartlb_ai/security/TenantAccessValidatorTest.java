package com.smartlb.smartlb_ai.security;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.CustomRole;
import com.smartlb.smartlb_ai.entity.RoutingPolicy;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantMembership;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.MembershipRole;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.*;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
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

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Cross-Tenant Security and Isolation Tests")
class TenantAccessValidatorTest {

    @Mock private UserRepository userRepository;
    @Mock private TenantRepository tenantRepository;
    @Mock private TenantMembershipRepository membershipRepository;
    @Mock private WebsiteRepository websiteRepository;
    @Mock private BackendServerRepository backendServerRepository;
    @Mock private RoutingPolicyRepository routingPolicyRepository;

    @InjectMocks
    private TenantAccessValidator accessValidator;

    private User customerA;
    private User customerB;
    private User adminUser;
    private Tenant tenantA;
    private Tenant tenantB;
    private Website websiteA;
    private Website websiteB;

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
        customerA = User.builder().id(1L).email("alice@a.com").role(Role.CUSTOMER).enabled(true).build();
        customerB = User.builder().id(2L).email("bob@b.com").role(Role.CUSTOMER).enabled(true).build();
        adminUser = User.builder().id(99L).email("admin@smartlb.ai").role(Role.ADMIN).enabled(true).build();

        tenantA = Tenant.builder().id(10L).name("Tenant A").slug("tenant-a").build();
        tenantB = Tenant.builder().id(20L).name("Tenant B").slug("tenant-b").build();

        websiteA = Website.builder().id(100L).tenant(tenantA).name("Web A").domain("a.com").status(WebsiteStatus.ACTIVE).build();
        websiteB = Website.builder().id(200L).tenant(tenantB).name("Web B").domain("b.com").status(WebsiteStatus.ACTIVE).build();
    }

    private void authenticateAs(User user) {
        UsernamePasswordAuthenticationToken auth =
            new UsernamePasswordAuthenticationToken(user.getEmail(), null, user.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
    }

    @Test
    @DisplayName("Customer A cannot access Tenant B")
    void customerA_cannotAccessTenantB() {
        authenticateAs(customerA);
        when(tenantRepository.findById(20L)).thenReturn(Optional.of(tenantB));
        when(membershipRepository.existsByUserAndTenant(customerA, tenantB)).thenReturn(false);

        assertThatThrownBy(() -> accessValidator.verifyAndGetTenant(20L))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("You do not have access to this tenant");
    }

    @Test
    @DisplayName("Admin user bypasses membership check and can access Tenant B")
    void admin_canAccessAnyTenant() {
        authenticateAs(adminUser);
        when(tenantRepository.findById(20L)).thenReturn(Optional.of(tenantB));

        Tenant result = accessValidator.verifyAndGetTenant(20L);
        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(20L);
    }

    @Test
    @DisplayName("Customer A cannot access Website belonging to Tenant B through Tenant A path")
    void customerA_cannotAccessCrossTenantWebsite() {
        authenticateAs(customerA);
        when(tenantRepository.findById(10L)).thenReturn(Optional.of(tenantA));
        when(membershipRepository.existsByUserAndTenant(customerA, tenantA)).thenReturn(true);
        // Website 200 does not belong to Tenant A
        when(websiteRepository.findByIdAndTenant(200L, tenantA)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accessValidator.verifyAndGetWebsite(10L, 200L))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasMessageContaining("Website not found with id: 200");
    }

    @Test
    @DisplayName("Server access rejected when server does not belong to the website")
    void serverAccess_rejectedWhenNotBelongingToWebsite() {
        authenticateAs(customerA);
        when(tenantRepository.findById(10L)).thenReturn(Optional.of(tenantA));
        when(membershipRepository.existsByUserAndTenant(customerA, tenantA)).thenReturn(true);
        when(websiteRepository.findByIdAndTenant(100L, tenantA)).thenReturn(Optional.of(websiteA));
        when(backendServerRepository.findByIdAndWebsite(999L, websiteA)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accessValidator.verifyAndGetServer(10L, 100L, 999L))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasMessageContaining("Backend server not found with id: 999");
    }

    @Test
    @DisplayName("Owner implicitly has all permissions within tenant")
    void owner_hasAllPermissions() {
        authenticateAs(customerA);
        when(tenantRepository.findById(10L)).thenReturn(Optional.of(tenantA));
        TenantMembership ownerMembership = TenantMembership.builder()
            .user(customerA)
            .tenant(tenantA)
            .membershipRole(MembershipRole.OWNER)
            .active(true)
            .build();
        when(membershipRepository.findByUserAndTenant(customerA, tenantA)).thenReturn(Optional.of(ownerMembership));

        assertThat(accessValidator.hasPermission(10L, "websites:write")).isTrue();
        assertThat(accessValidator.hasPermission(10L, "iam:manage")).isTrue();
    }

    @Test
    @DisplayName("Member with CustomRole has assigned permissions but lacks unassigned")
    void memberWithCustomRole_hasAssignedPermissionsOnly() {
        authenticateAs(customerA);
        when(tenantRepository.findById(10L)).thenReturn(Optional.of(tenantA));
        CustomRole role = CustomRole.builder()
            .name("Viewer")
            .permissions(java.util.Set.of("websites:read", "finops:read"))
            .build();
        TenantMembership memberMembership = TenantMembership.builder()
            .user(customerA)
            .tenant(tenantA)
            .membershipRole(MembershipRole.MEMBER)
            .customRole(role)
            .active(true)
            .build();
        when(membershipRepository.findByUserAndTenant(customerA, tenantA)).thenReturn(Optional.of(memberMembership));

        assertThat(accessValidator.hasPermission(10L, "websites:read")).isTrue();
        assertThat(accessValidator.hasPermission(10L, "finops:read")).isTrue();
        assertThat(accessValidator.hasPermission(10L, "iam:manage")).isFalse();
    }

    @Test
    @DisplayName("Inactive member has no permissions and verifyPermission throws AccessDeniedException")
    void inactiveMember_hasNoPermissions() {
        authenticateAs(customerA);
        when(tenantRepository.findById(10L)).thenReturn(Optional.of(tenantA));
        when(membershipRepository.existsByUserAndTenant(customerA, tenantA)).thenReturn(true);
        TenantMembership inactiveMembership = TenantMembership.builder()
            .user(customerA)
            .tenant(tenantA)
            .membershipRole(MembershipRole.OWNER)
            .active(false)
            .build();
        when(membershipRepository.findByUserAndTenant(customerA, tenantA)).thenReturn(Optional.of(inactiveMembership));

        assertThat(accessValidator.hasPermission(10L, "websites:read")).isFalse();
        assertThatThrownBy(() -> accessValidator.verifyPermission(10L, "websites:read"))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("User lacks required permission");
    }
}
