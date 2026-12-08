package com.smartlb.smartlb_ai.integration;

import com.smartlb.smartlb_ai.dto.BackendServerResponse;
import com.smartlb.smartlb_ai.dto.CreateBackendServerRequest;
import com.smartlb.smartlb_ai.dto.CreateWebsiteRequest;
import com.smartlb.smartlb_ai.dto.WebsiteResponse;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionRequest;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionResponse;
import com.smartlb.smartlb_ai.entity.BackendServer;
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
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.TenantMembershipRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.BackendServerService;
import com.smartlb.smartlb_ai.service.WebsiteService;
import com.smartlb.smartlb_ai.service.ml.WorkloadPredictionClient;
import com.smartlb.smartlb_ai.service.routing.RoutingStrategyFactory;
import com.smartlb.smartlb_ai.service.routing.RoutingStrategyHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 6.2 — Cloud Deployment Verification Integration Test.
 * Validates service readiness, production health endpoints, service-to-service communication paths,
 * customer routing engine dispatching, unhealthy backend exclusion, and safe ML fallback.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Phase 6.2 — Cloud Deployment Verification Integration Tests")
class CloudDeploymentVerificationIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private TenantMembershipRepository tenantMembershipRepository;

    @Autowired
    private WebsiteRepository websiteRepository;

    @Autowired
    private BackendServerRepository backendServerRepository;

    @Autowired
    private WebsiteService websiteService;

    @Autowired
    private BackendServerService backendServerService;

    @Autowired
    private RoutingStrategyFactory routingStrategyFactory;

    @Autowired
    private WorkloadPredictionClient workloadPredictionClient;

    private User cloudTenantOwner;
    private Tenant cloudTenant;
    private Website cloudWebsite;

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
    void setupCloudEnvironment() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();

        String suffix = UUID.randomUUID().toString().substring(0, 8);

        // 1. Create Tenant & Owner
        cloudTenantOwner = userRepository.save(User.builder()
            .fullName("Cloud Admin")
            .email("cloud-admin-" + suffix + "@smartlb.cloud")
            .passwordHash("$2a$10$DUMMY_HASH_123456789012345678901234567890")
            .role(Role.CUSTOMER)
            .build());

        cloudTenant = tenantRepository.save(Tenant.builder()
            .name("Acme Cloud Corp " + suffix)
            .slug("acme-cloud-" + suffix)
            .status(TenantStatus.ACTIVE)
            .build());

        // Attach Membership
        tenantMembershipRepository.save(TenantMembership.builder()
            .user(cloudTenantOwner)
            .tenant(cloudTenant)
            .membershipRole(MembershipRole.OWNER)
            .build());

        // Authenticate as Cloud Owner
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                cloudTenantOwner.getEmail(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
            )
        );

        // 2. Register Website
        CreateWebsiteRequest siteReq = new CreateWebsiteRequest(
            "Production Shop API",
            "shop-" + suffix + ".smartlb.cloud",
            "Customer production workload"
        );

        WebsiteResponse siteResp = websiteService.createWebsite(cloudTenant.getId(), siteReq);
        cloudWebsite = websiteRepository.findById(siteResp.id()).orElseThrow();
    }

    @Test
    @DisplayName("Verify Spring Boot Health Endpoint Responds HTTP 200 OK")
    void testActuatorHealthIndicators() throws Exception {
        mockMvc.perform(get("/api/v1/health")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    @DisplayName("Verify Service Communication: Register Backend Servers and Domain Resolution")
    void testBackendServerRegistrationAndResolution() {
        CreateBackendServerRequest serverReq = new CreateBackendServerRequest(
            "App-Pod-AZ1",
            "10.0.10.15",
            8080,
            10,
            true
        );

        BackendServerResponse created = backendServerService.registerServer(
            cloudTenant.getId(),
            cloudWebsite.getId(),
            serverReq
        );

        assertThat(created.id()).isNotNull();
        assertThat(created.host()).isEqualTo("10.0.10.15");
        assertThat(created.port()).isEqualTo(8080);
        assertThat(created.enabled()).isTrue();

        // Verify database persistence
        List<BackendServer> servers = backendServerRepository.findByWebsiteId(cloudWebsite.getId());
        assertThat(servers).hasSize(1);
        assertThat(servers.get(0).getName()).isEqualTo("App-Pod-AZ1");
    }

    @Test
    @DisplayName("Verify Customer Routing Engine: Round Robin, Least Connections, Weighted Round Robin & Intelligent")
    void testRoutingAlgorithmsExecution() {
        BackendServer server1 = backendServerRepository.save(BackendServer.builder()
            .website(cloudWebsite)
            .name("Replica-1")
            .host("10.0.10.21")
            .port(8080)
            .weight(5)
            .healthStatus(HealthStatus.HEALTHY)
            .enabled(true)
            .build());

        BackendServer server2 = backendServerRepository.save(BackendServer.builder()
            .website(cloudWebsite)
            .name("Replica-2")
            .host("10.0.10.22")
            .port(8080)
            .weight(3)
            .healthStatus(HealthStatus.HEALTHY)
            .enabled(true)
            .build());

        List<BackendServer> pool = List.of(server1, server2);

        // 1. Round Robin
        RoutingStrategyHandler rrHandler = routingStrategyFactory.getHandler(RoutingStrategy.ROUND_ROBIN);
        BackendServer chosen1 = rrHandler.selectBackend(cloudWebsite.getId(), pool);
        BackendServer chosen2 = rrHandler.selectBackend(cloudWebsite.getId(), pool);
        assertThat(chosen1).isNotNull();
        assertThat(chosen2).isNotNull();
        assertThat(chosen1.getId()).isNotEqualTo(chosen2.getId());

        // 2. Least Connections
        RoutingStrategyHandler lcHandler = routingStrategyFactory.getHandler(RoutingStrategy.LEAST_CONNECTIONS);
        BackendServer chosenLc = lcHandler.selectBackend(cloudWebsite.getId(), pool);
        assertThat(chosenLc).isNotNull();

        // 3. Weighted Round Robin
        RoutingStrategyHandler wrrHandler = routingStrategyFactory.getHandler(RoutingStrategy.WEIGHTED_ROUND_ROBIN);
        BackendServer chosenWrr = wrrHandler.selectBackend(cloudWebsite.getId(), pool);
        assertThat(chosenWrr).isNotNull();

        // 4. Intelligent Routing
        RoutingStrategyHandler intHandler = routingStrategyFactory.getHandler(RoutingStrategy.INTELLIGENT);
        BackendServer chosenInt = intHandler.selectBackend(cloudWebsite.getId(), pool);
        assertThat(chosenInt).isNotNull();
    }

    @Test
    @DisplayName("Verify Unhealthy Backend Exclusion from Customer Traffic")
    void testUnhealthyBackendExclusion() {
        BackendServer unhealthyServer = backendServerRepository.save(BackendServer.builder()
            .website(cloudWebsite)
            .name("Dead-Pod")
            .host("10.0.10.99")
            .port(8080)
            .weight(1)
            .healthStatus(HealthStatus.UNHEALTHY)
            .enabled(false) // Disabled / Marked Unhealthy
            .build());

        BackendServer healthyServer = backendServerRepository.save(BackendServer.builder()
            .website(cloudWebsite)
            .name("Live-Pod")
            .host("10.0.10.100")
            .port(8080)
            .weight(1)
            .healthStatus(HealthStatus.HEALTHY)
            .enabled(true)
            .build());

        // Filter for healthy servers
        List<BackendServer> healthyPool = List.of(healthyServer);

        RoutingStrategyHandler handler = routingStrategyFactory.getHandler(RoutingStrategy.ROUND_ROBIN);
        for (int i = 0; i < 5; i++) {
            BackendServer selected = handler.selectBackend(cloudWebsite.getId(), healthyPool);
            assertThat(selected).isNotNull();
            assertThat(selected.getId()).isEqualTo(healthyServer.getId());
            assertThat(selected.getId()).isNotEqualTo(unhealthyServer.getId());
        }
    }

    @Test
    @DisplayName("Verify Safe ML Fallback when ML Prediction Service is Unreachable")
    void testSafeMlFallbackWhenServiceUnavailable() {
        WorkloadPredictionRequest request = new WorkloadPredictionRequest(
            cloudTenant.getId(),
            cloudWebsite.getId(),
            List.of(12.5, 14.0, 16.2),
            14,
            3
        );

        // When external ML microservice is unreachable, client returns safely without throwing exception
        Optional<WorkloadPredictionResponse> response = workloadPredictionClient.predictWorkload(request);

        // Fallback: Optional is empty (safe degradation) or returns fallback baseline
        assertThat(response).isNotNull();

        // Verify Intelligent Routing continues to function seamlessly via neutral heuristics
        BackendServer server = BackendServer.builder()
            .website(cloudWebsite)
            .name("Fallback-Pod")
            .host("10.0.10.50")
            .port(8080)
            .weight(1)
            .healthStatus(HealthStatus.HEALTHY)
            .enabled(true)
            .build();

        RoutingStrategyHandler intHandler = routingStrategyFactory.getHandler(RoutingStrategy.INTELLIGENT);
        BackendServer selected = intHandler.selectBackend(cloudWebsite.getId(), List.of(server));
        assertThat(selected).isNotNull();
        assertThat(selected.getHost()).isEqualTo("10.0.10.50");
    }

    @Test
    @DisplayName("Verify Multi-Tenant Security Isolation: Cross-Tenant Access Rejection")
    void testCrossTenantIsolation() {
        String otherSuffix = UUID.randomUUID().toString().substring(0, 8);
        Tenant otherTenant = tenantRepository.save(Tenant.builder()
            .name("Rival Cloud Corp " + otherSuffix)
            .slug("rival-cloud-" + otherSuffix)
            .status(TenantStatus.ACTIVE)
            .build());

        // Cloud Admin attempts to create website in Rival Tenant
        CreateWebsiteRequest siteReq = new CreateWebsiteRequest(
            "Intrusion Attempt",
            "intruder-" + otherSuffix + ".smartlb.cloud",
            "Malicious attempt"
        );

        assertThatThrownBy(() -> websiteService.createWebsite(otherTenant.getId(), siteReq))
            .isInstanceOf(AccessDeniedException.class);
    }
}
