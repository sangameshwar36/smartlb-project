package com.smartlb.smartlb_ai.integration;

import com.smartlb.smartlb_ai.dto.AuthResponse;
import com.smartlb.smartlb_ai.dto.LoginRequest;
import com.smartlb.smartlb_ai.dto.RegisterRequest;
import com.smartlb.smartlb_ai.dto.UserResponse;
import com.smartlb.smartlb_ai.dto.billing.QuotaStatusResponse;
import com.smartlb.smartlb_ai.dto.dr.DisasterRecoveryDrillResponse;
import com.smartlb.smartlb_ai.dto.dr.TriggerDrillRequest;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.RoutingPolicy;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantMembership;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.DisasterScenarioType;
import com.smartlb.smartlb_ai.enums.DrillStatus;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.MembershipRole;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.enums.TenantStatus;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.RoutingPolicyRepository;
import com.smartlb.smartlb_ai.repository.TenantMembershipRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.AuthService;
import com.smartlb.smartlb_ai.service.billing.QuotaEnforcementService;
import com.smartlb.smartlb_ai.service.billing.SubscriptionLifecycleService;
import com.smartlb.smartlb_ai.service.billing.UsageMeteringService;
import com.smartlb.smartlb_ai.service.dr.DisasterRecoveryService;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import com.smartlb.smartlb_ai.service.routing.RoutingStrategyFactory;
import com.smartlb.smartlb_ai.service.routing.RoutingStrategyHandler;
import com.smartlb.smartlb_ai.service.telemetry.RequestTelemetryEvent;
import com.smartlb.smartlb_ai.service.telemetry.TelemetryCollectorService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Phase 5.15 — Customer Journey End-to-End Integration Test")
class CustomerJourneyEndToEndIntegrationTest {

    @Autowired
    private AuthService authService;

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
    private RoutingStrategyFactory routingStrategyFactory;

    @Autowired
    private TelemetryCollectorService telemetryCollectorService;

    @Autowired
    private SubscriptionLifecycleService subscriptionLifecycleService;

    @Autowired
    private QuotaEnforcementService quotaEnforcementService;

    @Autowired
    private UsageMeteringService usageMeteringService;

    @Autowired
    private AuditLoggingService auditLoggingService;

    @Autowired
    private DisasterRecoveryService disasterRecoveryService;

    @Test
    @Transactional
    void testCompleteCustomerJourneyLifecycle() {
        String uniqueSuffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "customer_" + uniqueSuffix + "@acme-enterprise.com";
        String password = "SecureEnterprisePassword123!";

        // 1. User Registration & Authentication
        RegisterRequest registerReq = new RegisterRequest("Enterprise Customer", email, password);
        UserResponse registerResp = authService.register(registerReq);
        assertThat(registerResp).isNotNull();
        assertThat(registerResp.email()).isEqualTo(email.toLowerCase());

        LoginRequest loginReq = new LoginRequest(email, password);
        AuthResponse loginResp = authService.login(loginReq);
        assertThat(loginResp.token()).isNotBlank();
        assertThat(loginResp.user().email()).isEqualTo(email.toLowerCase());

        User user = userRepository.findByEmail(email.toLowerCase()).orElseThrow();

        // 2. Tenant Creation and Plan Initialization
        Tenant tenant = new Tenant();
        tenant.setName("Acme Corp " + uniqueSuffix);
        tenant.setSlug("acme-" + uniqueSuffix);
        tenant.setStatus(TenantStatus.ACTIVE);
        tenant = tenantRepository.save(tenant);
        assertThat(tenant.getId()).isNotNull();

        TenantMembership membership = TenantMembership.builder()
            .user(user)
            .tenant(tenant)
            .membershipRole(MembershipRole.OWNER)
            .build();
        membershipRepository.save(membership);

        subscriptionLifecycleService.getOrCreateTenantSubscription(tenant.getId());

        // 3. Website Registration
        Website website = new Website();
        website.setTenant(tenant);
        website.setName("Acme API Gateway");
        website.setDomain("api-" + uniqueSuffix + ".acme.com");
        website.setStatus(WebsiteStatus.ACTIVE);
        website = websiteRepository.save(website);
        assertThat(website.getId()).isNotNull();

        // 4. Backend Server Registration (Dual replicas)
        BackendServer server1 = new BackendServer();
        server1.setWebsite(website);
        server1.setName("Acme-Replica-1");
        server1.setHost("10.0.1.10");
        server1.setPort(8080);
        server1.setWeight(100);
        server1.setHealthStatus(HealthStatus.HEALTHY);
        server1.setEnabled(true);
        server1 = backendServerRepository.save(server1);

        BackendServer server2 = new BackendServer();
        server2.setWebsite(website);
        server2.setName("Acme-Replica-2");
        server2.setHost("10.0.1.11");
        server2.setPort(8080);
        server2.setWeight(100);
        server2.setHealthStatus(HealthStatus.HEALTHY);
        server2.setEnabled(true);
        server2 = backendServerRepository.save(server2);

        // 5. Routing Policy Configuration
        RoutingPolicy policy = RoutingPolicy.builder()
            .website(website)
            .strategy(RoutingStrategy.INTELLIGENT)
            .enabled(true)
            .build();
        policy = routingPolicyRepository.save(policy);
        assertThat(policy.getStrategy()).isEqualTo(RoutingStrategy.INTELLIGENT);

        // 6. Backend Selection via Intelligent Routing
        RoutingStrategyHandler handler = routingStrategyFactory.getHandler(RoutingStrategy.INTELLIGENT);
        List<BackendServer> pool = List.of(server1, server2);
        BackendServer selectedServer = handler.selectBackend(website.getId(), pool);
        assertThat(selectedServer).isIn(server1, server2);

        // 7. Telemetry Event Ingestion
        RequestTelemetryEvent event1 = RequestTelemetryEvent.builder()
            .tenantId(tenant.getId())
            .websiteId(website.getId())
            .backendId(selectedServer.getId())
            .httpMethod("POST")
            .statusCode(200)
            .latencyMs(35L)
            .success(true)
            .timestamp(Instant.now())
            .build();
        telemetryCollectorService.recordRequest(event1);

        // 8. Subscription Usage Tracking and Quota Enforcement
        usageMeteringService.recordUsage(tenant.getId(), 1, 1, 0, 4820L);
        QuotaStatusResponse quotaStatus = quotaEnforcementService.getQuotaStatus(tenant.getId());
        assertThat(quotaStatus.requestUsage()).isGreaterThanOrEqualTo(1);

        // 9. Governance and Audit Logging
        auditLoggingService.logEvent(
            AuditCategory.RESOURCE_MANAGEMENT,
            "WEBSITE_ROUTING_CONFIGURED",
            email,
            "CUSTOMER",
            user.getId(),
            tenant.getId(),
            "WEBSITE",
            website.getId().toString(),
            AuditStatus.SUCCESS,
            Map.of("domain", website.getDomain()),
            "127.0.0.1",
            null
        );

        // 10. Disaster Recovery Simulation Drill
        TriggerDrillRequest drillReq = new TriggerDrillRequest(
            DisasterScenarioType.APPLICATION_CLUSTER_CRASH,
            "End-to-End customer journey operational validation"
        );

        DisasterRecoveryDrillResponse drillResp = disasterRecoveryService.executeDrill(drillReq, email);
        assertThat(drillResp.status()).isEqualTo(DrillStatus.COMPLETED_SUCCESS);
        assertThat(drillResp.rtoMet()).isTrue();
        assertThat(drillResp.measuredRtoSeconds()).isLessThanOrEqualTo(drillResp.targetRtoSeconds());
    }
}
