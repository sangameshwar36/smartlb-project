package com.smartlb.smartlb_ai.service.dr;

import com.smartlb.smartlb_ai.dto.dr.FailoverExecutionRequest;
import com.smartlb.smartlb_ai.dto.gtm.FailoverEventResponse;
import com.smartlb.smartlb_ai.entity.DeploymentRegion;
import com.smartlb.smartlb_ai.entity.FailoverEvent;
import com.smartlb.smartlb_ai.entity.GlobalRoutingConfiguration;
import com.smartlb.smartlb_ai.enums.FailoverStatus;
import com.smartlb.smartlb_ai.enums.RegionStatus;
import com.smartlb.smartlb_ai.repository.DeploymentRegionRepository;
import com.smartlb.smartlb_ai.repository.FailoverEventRepository;
import com.smartlb.smartlb_ai.repository.GlobalRoutingConfigurationRepository;
import com.smartlb.smartlb_ai.service.region.DistributedCoordinationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Enterprise Multi-Region Failover Orchestrator Tests")
class EnterpriseFailoverOrchestratorTest {

    @Mock private DeploymentRegionRepository regionRepository;
    @Mock private FailoverEventRepository failoverEventRepository;
    @Mock private GlobalRoutingConfigurationRepository routingConfigRepository;
    @Mock private DistributedCoordinationService coordinationService;

    @InjectMocks
    private EnterpriseFailoverOrchestrator failoverOrchestrator;

    private DeploymentRegion sourceRegion;
    private DeploymentRegion targetRegion;
    private GlobalRoutingConfiguration globalConfig;

    @BeforeEach
    void setUp() {
        sourceRegion = DeploymentRegion.builder()
                .regionId("us-east-1")
                .name("US East Primary")
                .status(RegionStatus.ACTIVE)
                .priority(1)
                .build();

        targetRegion = DeploymentRegion.builder()
                .regionId("eu-central-1")
                .name("EU Central Secondary")
                .status(RegionStatus.ACTIVE)
                .priority(2)
                .build();

        globalConfig = GlobalRoutingConfiguration.builder()
                .id(1L)
                .primaryRegionId("us-east-1")
                .secondaryRegionId("eu-central-1")
                .build();
    }

    @Test
    @DisplayName("Should execute orchestrated failover successfully and shift primary pointer")
    void testExecuteFailoverSuccess() {
        when(regionRepository.findByRegionId("us-east-1")).thenReturn(Optional.of(sourceRegion));
        when(regionRepository.findByRegionId("eu-central-1")).thenReturn(Optional.of(targetRegion));
        when(failoverEventRepository.findFirstBySourceRegionIdOrderByDetectedAtDesc("us-east-1")).thenReturn(Optional.empty());
        when(coordinationService.tryAcquireLock(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        when(failoverEventRepository.save(any(FailoverEvent.class))).thenAnswer(i -> {
            FailoverEvent e = i.getArgument(0);
            e.setId(100L);
            return e;
        });
        when(routingConfigRepository.findFirstByWebsiteIdIsNull()).thenReturn(Optional.of(globalConfig));

        FailoverExecutionRequest request = new FailoverExecutionRequest("us-east-1", "eu-central-1", "Scheduled DR Drill", false);
        FailoverEventResponse response = failoverOrchestrator.executeOrchestratedFailover(request, "lead-architect@smartlb.io");

        assertThat(response).isNotNull();
        assertThat(response.getSourceRegionId()).isEqualTo("us-east-1");
        assertThat(response.getDestinationRegionId()).isEqualTo("eu-central-1");
        assertThat(response.getStatus()).isEqualTo(FailoverStatus.SUCCEEDED);
        assertThat(globalConfig.getPrimaryRegionId()).isEqualTo("eu-central-1");
        assertThat(sourceRegion.getPriority()).isEqualTo(2);
        assertThat(targetRegion.getPriority()).isEqualTo(1);
        verify(coordinationService).releaseLock(anyString(), anyString());
    }

    @Test
    @DisplayName("Should reject failover when source and destination are identical")
    void testRejectIdenticalRegions() {
        FailoverExecutionRequest request = new FailoverExecutionRequest("us-east-1", "us-east-1", "Invalid test", false);

        assertThatThrownBy(() -> failoverOrchestrator.executeOrchestratedFailover(request, "ops@smartlb.io"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cannot be identical");
    }

    @Test
    @DisplayName("Should enforce anti-flapping policy when cooldown interval has not elapsed")
    void testEnforceAntiFlappingCooldown() {
        FailoverEvent recentEvent = FailoverEvent.builder()
                .sourceRegionId("us-east-1")
                .destinationRegionId("eu-central-1")
                .status(FailoverStatus.SUCCEEDED)
                .detectedAt(Instant.now().minusSeconds(60)) // Only 60s ago (< 300s cooldown)
                .build();

        when(regionRepository.findByRegionId("us-east-1")).thenReturn(Optional.of(sourceRegion));
        when(regionRepository.findByRegionId("eu-central-1")).thenReturn(Optional.of(targetRegion));
        when(failoverEventRepository.findFirstBySourceRegionIdOrderByDetectedAtDesc("us-east-1"))
                .thenReturn(Optional.of(recentEvent));

        FailoverExecutionRequest request = new FailoverExecutionRequest("us-east-1", "eu-central-1", "Flapping attempt", false);

        assertThatThrownBy(() -> failoverOrchestrator.executeOrchestratedFailover(request, "ops@smartlb.io"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Anti-flapping policy");
    }
}
