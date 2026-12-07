package com.smartlb.smartlb_ai.service.region;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.gtm.FailoverEventResponse;
import com.smartlb.smartlb_ai.entity.DeploymentRegion;
import com.smartlb.smartlb_ai.entity.FailoverEvent;
import com.smartlb.smartlb_ai.enums.FailoverStatus;
import com.smartlb.smartlb_ai.enums.FailoverTrigger;
import com.smartlb.smartlb_ai.enums.RegionStatus;
import com.smartlb.smartlb_ai.repository.DeploymentRegionRepository;
import com.smartlb.smartlb_ai.repository.FailoverEventRepository;
import com.smartlb.smartlb_ai.repository.GlobalRoutingConfigurationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("GlobalFailoverService Unit Tests")
class GlobalFailoverServiceTest {

    @Mock
    private DeploymentRegionRepository regionRepository;

    @Mock
    private FailoverEventRepository failoverEventRepository;

    @Mock
    private GlobalRoutingConfigurationRepository routingConfigRepository;

    @Mock
    private DistributedCoordinationService coordinationService;

    @Mock
    private SmartLbProperties properties;

    @InjectMocks
    private GlobalFailoverService failoverService;

    private SmartLbProperties.RegionProperties regionProps;
    private DeploymentRegion sourceRegion;
    private DeploymentRegion destRegion;

    @BeforeEach
    void setUp() {
        regionProps = new SmartLbProperties.RegionProperties();
        regionProps.setCurrentRegionId("us-east-1");
        regionProps.setFailoverCooldownSeconds(300);

        sourceRegion = DeploymentRegion.builder()
            .regionId("us-east-1")
            .status(RegionStatus.UNAVAILABLE)
            .priority(1)
            .enabled(true)
            .build();

        destRegion = DeploymentRegion.builder()
            .regionId("eu-central-1")
            .status(RegionStatus.ACTIVE)
            .priority(2)
            .maxRpsCapacity(5000.0)
            .currentRps(100.0)
            .enabled(true)
            .build();
    }

    @Test
    @DisplayName("evaluateAndInitiateFailover initiates failover to healthy candidate when lock acquired")
    void testInitiateFailoverSuccess() {
        when(properties.getRegion()).thenReturn(regionProps);
        when(coordinationService.tryAcquireLock(any(), any(), any())).thenReturn(true);
        when(regionRepository.findByRegionId("us-east-1")).thenReturn(Optional.of(sourceRegion));
        when(failoverEventRepository.findFirstBySourceRegionIdAndStatusInOrderByDetectedAtDesc(eq("us-east-1"), any()))
            .thenReturn(Optional.empty());
        when(regionRepository.findByEnabledTrue()).thenReturn(List.of(sourceRegion, destRegion));
        when(failoverEventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Optional<FailoverEventResponse> resp = failoverService.evaluateAndInitiateFailover(
            "us-east-1",
            FailoverTrigger.HEALTH_CHECK_FAILURE,
            "Heartbeat lost",
            "{}"
        );

        assertThat(resp).isPresent();
        assertThat(resp.get().getSourceRegionId()).isEqualTo("us-east-1");
        assertThat(resp.get().getDestinationRegionId()).isEqualTo("eu-central-1");
        assertThat(resp.get().getStatus()).isEqualTo(FailoverStatus.SUCCEEDED);

        verify(coordinationService, times(1)).releaseLock(any(), any());
    }

    @Test
    @DisplayName("evaluateAndInitiateFailover suppresses execution when within cooldown period")
    void testFailoverCooldownSuppression() {
        when(properties.getRegion()).thenReturn(regionProps);
        when(coordinationService.tryAcquireLock(any(), any(), any())).thenReturn(true);
        when(regionRepository.findByRegionId("us-east-1")).thenReturn(Optional.of(sourceRegion));

        FailoverEvent recent = FailoverEvent.builder()
            .sourceRegionId("us-east-1")
            .detectedAt(Instant.now().minus(Duration.ofSeconds(60))) // 60s ago < 300s cooldown
            .status(FailoverStatus.SUCCEEDED)
            .build();

        when(failoverEventRepository.findFirstBySourceRegionIdAndStatusInOrderByDetectedAtDesc(eq("us-east-1"), any()))
            .thenReturn(Optional.of(recent));

        Optional<FailoverEventResponse> resp = failoverService.evaluateAndInitiateFailover(
            "us-east-1",
            FailoverTrigger.HEALTH_CHECK_FAILURE,
            "Heartbeat lost",
            "{}"
        );

        assertThat(resp).isEmpty();
        verify(failoverEventRepository, never()).save(any());
    }

    @Test
    @DisplayName("reverseFailover returns traffic to original region if restored to ACTIVE")
    void testReverseFailover() {
        sourceRegion.setStatus(RegionStatus.ACTIVE);

        FailoverEvent activeFailover = FailoverEvent.builder()
            .id(100L)
            .sourceRegionId("us-east-1")
            .destinationRegionId("eu-central-1")
            .status(FailoverStatus.SUCCEEDED)
            .detectedAt(Instant.now().minus(Duration.ofHours(1)))
            .build();

        when(failoverEventRepository.findById(100L)).thenReturn(Optional.of(activeFailover));
        when(regionRepository.findByRegionId("us-east-1")).thenReturn(Optional.of(sourceRegion));
        when(failoverEventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        FailoverEventResponse reversed = failoverService.reverseFailover(100L, "admin@smartlb.ai");

        assertThat(reversed.getStatus()).isEqualTo(FailoverStatus.REVERSED);
    }
}

