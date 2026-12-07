package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.RoutingPolicy;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.enums.TenantStatus;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.PageRequest;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@DisplayName("Phase 2 Repository Integration Tests")
class Phase2RepositoryIntegrationTest {

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private WebsiteRepository websiteRepository;

    @Autowired
    private BackendServerRepository backendServerRepository;

    @Autowired
    private RoutingPolicyRepository routingPolicyRepository;

    private Tenant tenant;
    private Website website;

    @BeforeEach
    void setUp() {
        tenant = entityManager.persistAndFlush(Tenant.builder()
            .name("Alpha Org").slug("alpha-org").status(TenantStatus.ACTIVE).build());

        website = Website.builder()
            .tenant(tenant)
            .name("Alpha API")
            .domain("api.alpha.org")
            .description("Main API gateway")
            .status(WebsiteStatus.ACTIVE)
            .build();
        website = entityManager.persistAndFlush(website);

        RoutingPolicy policy = RoutingPolicy.builder()
            .website(website)
            .strategy(RoutingStrategy.ROUND_ROBIN)
            .enabled(true)
            .build();
        entityManager.persistAndFlush(policy);
        website.setRoutingPolicy(policy);

        BackendServer server1 = BackendServer.builder()
            .website(website)
            .name("Server 1")
            .host("10.0.0.10")
            .port(8080)
            .weight(1)
            .enabled(true)
            .build();
        server1 = entityManager.persistAndFlush(server1);
        website.getServers().add(server1);
    }

    @Test
    @DisplayName("Website and associated server and routing policy persist correctly")
    void testPersistenceAndAssociations() {
        Optional<Website> found = websiteRepository.findByIdAndTenant(website.getId(), tenant);
        assertThat(found).isPresent();
        assertThat(found.get().getDomain()).isEqualTo("api.alpha.org");

        long serverCount = backendServerRepository.countByWebsite(website);
        assertThat(serverCount).isEqualTo(1);

        Optional<RoutingPolicy> policy = routingPolicyRepository.findByWebsite(website);
        assertThat(policy).isPresent();
        assertThat(policy.get().getStrategy()).isEqualTo(RoutingStrategy.ROUND_ROBIN);
    }

    @Test
    @DisplayName("Deleting website cascades and deletes associated backend servers and policy")
    void testCascadeDelete() {
        Long websiteId = website.getId();
        BackendServer server = website.getServers().get(0);
        Long serverId = server.getId();

        // Evict or find fresh managed instance
        Website managedWebsite = entityManager.find(Website.class, websiteId);
        websiteRepository.delete(managedWebsite);
        entityManager.flush();
        entityManager.clear();

        assertThat(websiteRepository.findById(websiteId)).isEmpty();
        assertThat(backendServerRepository.findById(serverId)).isEmpty();
        assertThat(routingPolicyRepository.findById(website.getRoutingPolicy().getId())).isEmpty();
    }

    @Test
    @DisplayName("Unique domain constraint prevents duplicate domain registration")
    void testUniqueDomainConstraint() {
        Website duplicate = Website.builder()
            .tenant(tenant)
            .name("Duplicate API")
            .domain("api.alpha.org")
            .status(WebsiteStatus.ACTIVE)
            .build();

        assertThatThrownBy(() -> {
            entityManager.persistAndFlush(duplicate);
        }).isInstanceOf(Exception.class);
    }

    @Test
    @DisplayName("Unique constraint prevents duplicate (website, host, port) registration")
    void testUniqueServerHostPortConstraint() {
        BackendServer duplicateServer = BackendServer.builder()
            .website(website)
            .name("Duplicate Server")
            .host("10.0.0.10")
            .port(8080)
            .weight(2)
            .enabled(true)
            .build();

        assertThatThrownBy(() -> {
            entityManager.persistAndFlush(duplicateServer);
        }).isInstanceOf(Exception.class);
    }
}
