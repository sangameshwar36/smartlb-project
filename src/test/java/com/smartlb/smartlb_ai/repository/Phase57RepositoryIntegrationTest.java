package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.DeploymentRegion;
import com.smartlb.smartlb_ai.entity.DistributedLock;
import com.smartlb.smartlb_ai.entity.FailoverEvent;
import com.smartlb.smartlb_ai.entity.GlobalRoutingConfiguration;
import com.smartlb.smartlb_ai.enums.FailoverStatus;
import com.smartlb.smartlb_ai.enums.FailoverTrigger;
import com.smartlb.smartlb_ai.enums.GlobalRoutingStrategy;
import com.smartlb.smartlb_ai.enums.RegionStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@DisplayName("Phase 5.7 Repository Integration Tests")
class Phase57RepositoryIntegrationTest {

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private DeploymentRegionRepository regionRepository;

    @Autowired
    private GlobalRoutingConfigurationRepository routingConfigRepository;

    @Autowired
    private FailoverEventRepository failoverEventRepository;

    @Autowired
    private DistributedLockRepository lockRepository;

    @Test
    @DisplayName("DeploymentRegionRepository CRUD and status queries")
    void testDeploymentRegionRepository() {
        DeploymentRegion region = DeploymentRegion.builder()
            .regionId("us-west-2")
            .name("US West (Oregon)")
            .geographicLocation("North America")
            .publicEntryPoint("https://us-west.smartlb.net")
            .managementEndpoint("http://localhost:8080")
            .status(RegionStatus.ACTIVE)
            .priority(1)
            .weight(50)
            .maxRpsCapacity(5000.0)
            .enabled(true)
            .build();

        DeploymentRegion saved = regionRepository.save(region);
        assertThat(saved.getId()).isNotNull();

        Optional<DeploymentRegion> found = regionRepository.findByRegionId("us-west-2");
        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("US West (Oregon)");

        boolean exists = regionRepository.existsByRegionId("us-west-2");
        assertThat(exists).isTrue();

        List<DeploymentRegion> active = regionRepository.findByStatus(RegionStatus.ACTIVE);
        assertThat(active).isNotEmpty();
    }

    @Test
    @DisplayName("GlobalRoutingConfigurationRepository queries")
    void testGlobalRoutingConfigurationRepository() {
        GlobalRoutingConfiguration config = GlobalRoutingConfiguration.builder()
            .websiteId(500L)
            .tenantId(10L)
            .strategy(GlobalRoutingStrategy.LATENCY_AWARE)
            .primaryRegionId("us-east-1")
            .secondaryRegionId("eu-central-1")
            .failoverThreshold(3)
            .cooldownSeconds(300)
            .build();

        routingConfigRepository.save(config);

        Optional<GlobalRoutingConfiguration> found = routingConfigRepository.findByWebsiteId(500L);
        assertThat(found).isPresent();
        assertThat(found.get().getStrategy()).isEqualTo(GlobalRoutingStrategy.LATENCY_AWARE);
    }

    @Test
    @DisplayName("FailoverEventRepository audit queries and pagination")
    void testFailoverEventRepository() {
        FailoverEvent evt = FailoverEvent.builder()
            .tenantId(10L)
            .websiteId(500L)
            .sourceRegionId("us-east-1")
            .destinationRegionId("eu-central-1")
            .triggerType(FailoverTrigger.HEALTH_CHECK_FAILURE)
            .status(FailoverStatus.SUCCEEDED)
            .reason("3 consecutive probe timeouts")
            .initiatedBy("AutomatedEngine")
            .detectedAt(Instant.now())
            .build();

        failoverEventRepository.save(evt);

        Page<FailoverEvent> page = failoverEventRepository.findByTenantIdOrderByDetectedAtDesc(10L, PageRequest.of(0, 10));
        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).getSourceRegionId()).isEqualTo("us-east-1");
    }

    @Test
    @DisplayName("DistributedLockRepository lease expiration and release")
    void testDistributedLockRepository() {
        Instant now = Instant.now();
        DistributedLock lock = DistributedLock.builder()
            .lockKey("GTM_TEST_KEY")
            .lockedBy("node-alpha")
            .acquiredAt(now)
            .expiresAt(now.plus(30, ChronoUnit.SECONDS))
            .build();

        lockRepository.save(lock);

        Optional<DistributedLock> found = lockRepository.findById("GTM_TEST_KEY");
        assertThat(found).isPresent();

        int released = lockRepository.releaseLock("GTM_TEST_KEY", "node-alpha");
        assertThat(released).isEqualTo(1);

        Optional<DistributedLock> afterRelease = lockRepository.findById("GTM_TEST_KEY");
        assertThat(afterRelease).isEmpty();
    }
}

