package com.smartlb.smartlb_ai.security;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.RoutingPolicy;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantMembership;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.MembershipRole;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.enums.TenantStatus;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.RoutingPolicyRepository;
import com.smartlb.smartlb_ai.repository.TenantMembershipRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Phase 5.15 — Multi-Tenant Security Isolation Integration Tests")
class MultiTenantSecurityIsolationIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private TenantMembershipRepository membershipRepository;

    @Autowired
    private WebsiteRepository websiteRepository;

    @Autowired
    private BackendServerRepository backendServerRepository;

    @Autowired
    private RoutingPolicyRepository routingPolicyRepository;

    @Autowired
    private TenantAccessValidator tenantAccessValidator;

    private User userTenantA;
    private User userTenantB;
    private Tenant tenantA;
    private Tenant tenantB;
    private Website websiteTenantA;
    private Website websiteTenantB;
    private BackendServer serverTenantA;
    private BackendServer serverTenantB;
    private RoutingPolicy policyTenantA;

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
    @Transactional
    void setupTenantsAndUsers() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        // User A
        userTenantA = User.builder()
            .fullName("Alice Tenant A")
            .email("alice_" + suffix + "@tenanta.com")
            .passwordHash("HashPassword123!")
            .role(Role.CUSTOMER)
            .build();
        userTenantA = userRepository.save(userTenantA);

        // User B
        userTenantB = User.builder()
            .fullName("Bob Tenant B")
            .email("bob_" + suffix + "@tenantb.com")
            .passwordHash("HashPassword123!")
            .role(Role.CUSTOMER)
            .build();
        userTenantB = userRepository.save(userTenantB);

        // Tenant A
        tenantA = new Tenant();
        tenantA.setName("Tenant A " + suffix);
        tenantA.setSlug("tenanta-" + suffix);
        tenantA.setStatus(TenantStatus.ACTIVE);
        tenantA = tenantRepository.save(tenantA);

        TenantMembership memA = TenantMembership.builder()
            .user(userTenantA)
            .tenant(tenantA)
            .membershipRole(MembershipRole.OWNER)
            .build();
        membershipRepository.save(memA);

        // Tenant B
        tenantB = new Tenant();
        tenantB.setName("Tenant B " + suffix);
        tenantB.setSlug("tenantb-" + suffix);
        tenantB.setStatus(TenantStatus.ACTIVE);
        tenantB = tenantRepository.save(tenantB);

        TenantMembership memB = TenantMembership.builder()
            .user(userTenantB)
            .tenant(tenantB)
            .membershipRole(MembershipRole.OWNER)
            .build();
        membershipRepository.save(memB);

        // Website A
        websiteTenantA = new Website();
        websiteTenantA.setTenant(tenantA);
        websiteTenantA.setName("App A");
        websiteTenantA.setDomain("app-a-" + suffix + ".com");
        websiteTenantA.setStatus(WebsiteStatus.ACTIVE);
        websiteTenantA = websiteRepository.save(websiteTenantA);

        // Website B
        websiteTenantB = new Website();
        websiteTenantB.setTenant(tenantB);
        websiteTenantB.setName("App B");
        websiteTenantB.setDomain("app-b-" + suffix + ".com");
        websiteTenantB.setStatus(WebsiteStatus.ACTIVE);
        websiteTenantB = websiteRepository.save(websiteTenantB);

        // Server A
        serverTenantA = new BackendServer();
        serverTenantA.setWebsite(websiteTenantA);
        serverTenantA.setName("Server-A");
        serverTenantA.setHost("10.0.1.100");
        serverTenantA.setPort(8080);
        serverTenantA.setWeight(100);
        serverTenantA.setHealthStatus(HealthStatus.HEALTHY);
        serverTenantA.setEnabled(true);
        serverTenantA = backendServerRepository.save(serverTenantA);

        // Server B
        serverTenantB = new BackendServer();
        serverTenantB.setWebsite(websiteTenantB);
        serverTenantB.setName("Server-B");
        serverTenantB.setHost("10.0.2.100");
        serverTenantB.setPort(8080);
        serverTenantB.setWeight(100);
        serverTenantB.setHealthStatus(HealthStatus.HEALTHY);
        serverTenantB.setEnabled(true);
        serverTenantB = backendServerRepository.save(serverTenantB);

        // Policy A
        policyTenantA = RoutingPolicy.builder()
            .website(websiteTenantA)
            .strategy(RoutingStrategy.ROUND_ROBIN)
            .enabled(true)
            .build();
        policyTenantA = routingPolicyRepository.save(policyTenantA);
    }

    private void authenticateAs(User user) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
            user.getEmail(),
            null,
            List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    @Transactional
    void testTenantCannotAccessAnotherTenantsOrganization() {
        authenticateAs(userTenantA);

        // User A accessing Tenant A succeeds
        Tenant verifiedA = tenantAccessValidator.verifyAndGetTenant(tenantA.getId());
        assertThat(verifiedA.getId()).isEqualTo(tenantA.getId());

        // User A attempting to access Tenant B throws AccessDeniedException
        assertThatThrownBy(() -> tenantAccessValidator.verifyAndGetTenant(tenantB.getId()))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("You do not have access to this tenant");
    }

    @Test
    @Transactional
    void testTenantCannotAccessAnotherTenantsWebsite() {
        authenticateAs(userTenantA);

        // Accessing Website A via Tenant A succeeds
        Website verifiedW = tenantAccessValidator.verifyAndGetWebsite(tenantA.getId(), websiteTenantA.getId());
        assertThat(verifiedW.getId()).isEqualTo(websiteTenantA.getId());

        // Accessing Website B via Tenant B throws AccessDeniedException
        assertThatThrownBy(() -> tenantAccessValidator.verifyAndGetWebsite(tenantB.getId(), websiteTenantB.getId()))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("You do not have access to this tenant");
    }

    @Test
    @Transactional
    void testTenantCannotAccessAnotherTenantsBackendServer() {
        authenticateAs(userTenantA);

        // Accessing Server A via Tenant A and Website A succeeds
        BackendServer verifiedS = tenantAccessValidator.verifyAndGetServer(tenantA.getId(), websiteTenantA.getId(), serverTenantA.getId());
        assertThat(verifiedS.getId()).isEqualTo(serverTenantA.getId());

        // Accessing Server B via Tenant B throws AccessDeniedException
        assertThatThrownBy(() -> tenantAccessValidator.verifyAndGetServer(tenantB.getId(), websiteTenantB.getId(), serverTenantB.getId()))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @Transactional
    void testAdminBypassesTenantOwnershipLegitimately() {
        User adminUser = User.builder()
            .fullName("Root Administrator")
            .email("root_admin_" + UUID.randomUUID().toString().substring(0, 8) + "@smartlb.ai")
            .passwordHash("AdminHash123!")
            .role(Role.ADMIN)
            .build();
        adminUser = userRepository.save(adminUser);

        authenticateAs(adminUser);

        // Admin can inspect both Tenant A and Tenant B
        Tenant verifiedA = tenantAccessValidator.verifyAndGetTenant(tenantA.getId());
        Tenant verifiedB = tenantAccessValidator.verifyAndGetTenant(tenantB.getId());
        assertThat(verifiedA.getId()).isEqualTo(tenantA.getId());
        assertThat(verifiedB.getId()).isEqualTo(tenantB.getId());
    }
}
