package com.smartlb.smartlb_ai.security;

import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.*;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.SecurityMonitoringService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Tenant Isolation & IDOR Security Integration Tests")
class TenantIsolationAndIdorSecurityTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private TenantRepository tenantRepository;
    @Mock
    private TenantMembershipRepository membershipRepository;
    @Mock
    private WebsiteRepository websiteRepository;
    @Mock
    private BackendServerRepository backendServerRepository;
    @Mock
    private RoutingPolicyRepository routingPolicyRepository;
    @Mock
    private SecurityMonitoringService securityMonitoringService;

    private TenantAccessValidator validator;

    private User customerUser;
    private User adminUser;
    private Tenant tenantA;
    private Tenant tenantB;
    private Website websiteA;
    private BackendServer backendA;

    @BeforeEach
    void setUp() {
        validator = new TenantAccessValidator(
            userRepository,
            tenantRepository,
            membershipRepository,
            websiteRepository,
            backendServerRepository,
            routingPolicyRepository,
            securityMonitoringService
        );

        customerUser = User.builder().id(101L).email("customer@tenant-a.com").role(Role.CUSTOMER).build();
        adminUser = User.builder().id(999L).email("admin@smartlb.ai").role(Role.ADMIN).build();

        tenantA = Tenant.builder().id(1L).name("Tenant A").build();
        tenantB = Tenant.builder().id(2L).name("Tenant B").build();

        websiteA = Website.builder().id(10L).tenant(tenantA).domain("tenant-a.com").name("Site A").build();
        backendA = BackendServer.builder().id(100L).website(websiteA).host("10.0.1.10").port(8080).build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(User user) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
            user.getEmail(),
            "credentials",
            List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
    }

    @Test
    @DisplayName("CUSTOMER accessing their own tenant succeeds")
    void customerAccessingOwnTenant_success() {
        authenticateAs(customerUser);
        when(tenantRepository.findById(1L)).thenReturn(Optional.of(tenantA));
        when(membershipRepository.existsByUserAndTenant(customerUser, tenantA)).thenReturn(true);

        Tenant result = validator.verifyAndGetTenant(1L);
        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("CUSTOMER accessing another tenant triggers IDOR defense and throws AccessDeniedException")
    void customerAccessingAnotherTenant_throwsAccessDenied() {
        authenticateAs(customerUser);
        when(tenantRepository.findById(2L)).thenReturn(Optional.of(tenantB));
        when(membershipRepository.existsByUserAndTenant(customerUser, tenantB)).thenReturn(false);

        assertThatThrownBy(() -> validator.verifyAndGetTenant(2L))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("You do not have access to this tenant.");
    }

    @Test
    @DisplayName("ADMIN role can access any tenant without requiring explicit membership")
    void adminCanAccessAnyTenant() {
        authenticateAs(adminUser);
        when(tenantRepository.findById(2L)).thenReturn(Optional.of(tenantB));

        Tenant result = validator.verifyAndGetTenant(2L);
        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("CUSTOMER accessing website belonging to another tenant throws ResourceNotFoundException")
    void customerAccessingCrossTenantWebsite_throwsNotFound() {
        authenticateAs(customerUser);
        when(tenantRepository.findById(1L)).thenReturn(Optional.of(tenantA));
        when(membershipRepository.existsByUserAndTenant(customerUser, tenantA)).thenReturn(true);
        // Website 20 does not belong to Tenant A
        when(websiteRepository.findByIdAndTenant(20L, tenantA)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> validator.verifyAndGetWebsite(1L, 20L))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasMessageContaining("Website not found with id: 20 for tenant: 1");
    }

    @Test
    @DisplayName("CUSTOMER accessing backend server belonging to another website throws ResourceNotFoundException")
    void customerAccessingCrossTenantBackendServer_throwsNotFound() {
        authenticateAs(customerUser);
        when(tenantRepository.findById(1L)).thenReturn(Optional.of(tenantA));
        when(membershipRepository.existsByUserAndTenant(customerUser, tenantA)).thenReturn(true);
        when(websiteRepository.findByIdAndTenant(10L, tenantA)).thenReturn(Optional.of(websiteA));
        when(backendServerRepository.findByIdAndWebsite(999L, websiteA)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> validator.verifyAndGetServer(1L, 10L, 999L))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasMessageContaining("Backend server not found with id: 999 for website: 10");
    }

    @Test
    @DisplayName("Unauthenticated request accessing tenant throws AccessDeniedException")
    void unauthenticatedRequest_throwsAccessDenied() {
        SecurityContextHolder.clearContext();

        assertThatThrownBy(() -> validator.verifyAndGetTenant(1L))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("User is not authenticated");
    }
}
