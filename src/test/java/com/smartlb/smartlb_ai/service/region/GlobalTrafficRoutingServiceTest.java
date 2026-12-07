package com.smartlb.smartlb_ai.service.region;

import com.smartlb.smartlb_ai.dto.gtm.GlobalRoutingDecisionResponse;
import com.smartlb.smartlb_ai.entity.DeploymentRegion;
import com.smartlb.smartlb_ai.entity.GlobalRoutingConfiguration;
import com.smartlb.smartlb_ai.enums.GlobalRoutingStrategy;
import com.smartlb.smartlb_ai.enums.RegionStatus;
import com.smartlb.smartlb_ai.repository.DeploymentRegionRepository;
import com.smartlb.smartlb_ai.repository.GlobalRoutingConfigurationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("GlobalTrafficRoutingService Unit Tests")
class GlobalTrafficRoutingServiceTest {

    @Mock
    private DeploymentRegionRepository regionRepository;

    @Mock
    private GlobalRoutingConfigurationRepository routingConfigRepository;

    @InjectMocks
    private GlobalTrafficRoutingService routingService;

    private DeploymentRegion rEast;
    private DeploymentRegion rEu;
    private DeploymentRegion rAp;

    @BeforeEach
    void setUp() {
        rEast = DeploymentRegion.builder()
            .regionId("us-east-1")
            .name("US East")
            .status(RegionStatus.ACTIVE)
            .priority(1)
            .weight(60)
            .avgLatencyMs(20.0)
            .maxRpsCapacity(5000.0)
            .currentRps(1000.0) // 4000 headroom
            .enabled(true)
            .build();

        rEu = DeploymentRegion.builder()
            .regionId("eu-central-1")
            .name("EU Central")
            .status(RegionStatus.ACTIVE)
            .priority(2)
            .weight(30)
            .avgLatencyMs(35.0)
            .maxRpsCapacity(4000.0)
            .currentRps(500.0) // 3500 headroom
            .enabled(true)
            .build();

        rAp = DeploymentRegion.builder()
            .regionId("ap-south-1")
            .name("AP South")
            .status(RegionStatus.ACTIVE)
            .priority(3)
            .weight(10)
            .avgLatencyMs(15.0) // Lowest latency
            .maxRpsCapacity(8000.0)
            .currentRps(1000.0) // 7000 headroom (highest)
            .enabled(true)
            .build();
    }

    @Test
    @DisplayName("PRIMARY_SECONDARY routes to primary when ACTIVE")
    void testPrimarySecondaryHealthy() {
        GlobalRoutingConfiguration cfg = GlobalRoutingConfiguration.builder()
            .strategy(GlobalRoutingStrategy.PRIMARY_SECONDARY)
            .primaryRegionId("us-east-1")
            .secondaryRegionId("eu-central-1")
            .build();

        when(routingConfigRepository.findByWebsiteId(10L)).thenReturn(Optional.of(cfg));
        when(regionRepository.findByEnabledTrue()).thenReturn(List.of(rEast, rEu, rAp));
        when(regionRepository.findByRegionId("us-east-1")).thenReturn(Optional.of(rEast));

        GlobalRoutingDecisionResponse decision = routingService.resolveTargetRegion(10L, "198.51.100.1");

        assertThat(decision.getSelectedRegionId()).isEqualTo("us-east-1");
        assertThat(decision.isFailoverRoute()).isFalse();
    }

    @Test
    @DisplayName("PRIMARY_SECONDARY fails over to secondary when primary is UNAVAILABLE")
    void testPrimarySecondaryFailover() {
        rEast.setStatus(RegionStatus.UNAVAILABLE);

        GlobalRoutingConfiguration cfg = GlobalRoutingConfiguration.builder()
            .strategy(GlobalRoutingStrategy.PRIMARY_SECONDARY)
            .primaryRegionId("us-east-1")
            .secondaryRegionId("eu-central-1")
            .build();

        when(routingConfigRepository.findByWebsiteId(10L)).thenReturn(Optional.of(cfg));
        when(regionRepository.findByEnabledTrue()).thenReturn(List.of(rEast, rEu, rAp));
        when(regionRepository.findByRegionId("us-east-1")).thenReturn(Optional.of(rEast));
        when(regionRepository.findByRegionId("eu-central-1")).thenReturn(Optional.of(rEu));

        GlobalRoutingDecisionResponse decision = routingService.resolveTargetRegion(10L, "198.51.100.1");

        assertThat(decision.getSelectedRegionId()).isEqualTo("eu-central-1");
        assertThat(decision.isFailoverRoute()).isTrue();
    }

    @Test
    @DisplayName("LATENCY_AWARE routes to region with lowest measured latency")
    void testLatencyAwareRouting() {
        GlobalRoutingConfiguration cfg = GlobalRoutingConfiguration.builder()
            .strategy(GlobalRoutingStrategy.LATENCY_AWARE)
            .build();

        when(routingConfigRepository.findByWebsiteId(10L)).thenReturn(Optional.of(cfg));
        when(regionRepository.findByEnabledTrue()).thenReturn(List.of(rEast, rEu, rAp));

        GlobalRoutingDecisionResponse decision = routingService.resolveTargetRegion(10L, "198.51.100.1");

        // rAp has 15.0ms latency, lowest among the three
        assertThat(decision.getSelectedRegionId()).isEqualTo("ap-south-1");
    }

    @Test
    @DisplayName("CAPACITY_AWARE routes to region with maximum headroom")
    void testCapacityAwareRouting() {
        GlobalRoutingConfiguration cfg = GlobalRoutingConfiguration.builder()
            .strategy(GlobalRoutingStrategy.CAPACITY_AWARE)
            .build();

        when(routingConfigRepository.findByWebsiteId(10L)).thenReturn(Optional.of(cfg));
        when(regionRepository.findByEnabledTrue()).thenReturn(List.of(rEast, rEu, rAp));

        GlobalRoutingDecisionResponse decision = routingService.resolveTargetRegion(10L, "198.51.100.1");

        // rAp has 7000 RPS headroom (8000 max - 1000 current)
        assertThat(decision.getSelectedRegionId()).isEqualTo("ap-south-1");
    }
}

