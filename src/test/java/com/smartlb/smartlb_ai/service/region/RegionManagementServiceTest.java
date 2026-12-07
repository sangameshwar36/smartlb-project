package com.smartlb.smartlb_ai.service.region;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.region.CreateRegionRequest;
import com.smartlb.smartlb_ai.dto.region.RegionCapacityResponse;
import com.smartlb.smartlb_ai.dto.region.RegionResponse;
import com.smartlb.smartlb_ai.dto.region.UpdateRegionRequest;
import com.smartlb.smartlb_ai.entity.DeploymentRegion;
import com.smartlb.smartlb_ai.enums.RegionStatus;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.DeploymentRegionRepository;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RegionManagementService Unit Tests")
class RegionManagementServiceTest {

    @Mock
    private DeploymentRegionRepository regionRepository;

    @Mock
    private SmartLbProperties properties;

    @InjectMocks
    private RegionManagementService managementService;

    private DeploymentRegion sampleRegion;

    @BeforeEach
    void setUp() {
        sampleRegion = DeploymentRegion.builder()
            .id(1L)
            .regionId("us-east-1")
            .name("US East (N. Virginia)")
            .geographicLocation("North America")
            .publicEntryPoint("https://us-east.smartlb.net")
            .managementEndpoint("http://localhost:8080")
            .status(RegionStatus.ACTIVE)
            .priority(1)
            .weight(50)
            .maxRpsCapacity(5000.0)
            .currentRps(100.0)
            .enabled(true)
            .build();
    }

    @Test
    @DisplayName("seedDefaultRegionsIfEmpty seeds default topology when repository is empty")
    void testSeedDefaultRegions() {
        when(regionRepository.count()).thenReturn(0L);

        managementService.seedDefaultRegionsIfEmpty();

        verify(regionRepository, times(1)).saveAll(any());
    }

    @Test
    @DisplayName("seedDefaultRegionsIfEmpty skips seeding when regions already exist")
    void testSeedSkippedWhenNotEmpty() {
        when(regionRepository.count()).thenReturn(3L);

        managementService.seedDefaultRegionsIfEmpty();

        verify(regionRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("createRegion creates new region and rejects duplicate regionId")
    void testCreateRegion() {
        CreateRegionRequest req = CreateRegionRequest.builder()
            .regionId("eu-west-1")
            .name("EU West (Ireland)")
            .geographicLocation("Europe")
            .publicEntryPoint("https://eu-west.smartlb.net")
            .managementEndpoint("http://backend-euwest:8080")
            .maxRpsCapacity(4000.0)
            .build();

        when(regionRepository.existsByRegionId("eu-west-1")).thenReturn(false);
        when(regionRepository.save(any(DeploymentRegion.class))).thenAnswer(inv -> {
            DeploymentRegion r = inv.getArgument(0);
            r.setId(10L);
            return r;
        });

        RegionResponse resp = managementService.createRegion(req);
        assertThat(resp.getRegionId()).isEqualTo("eu-west-1");
        assertThat(resp.getStatus()).isEqualTo(RegionStatus.ACTIVE);

        when(regionRepository.existsByRegionId("eu-west-1")).thenReturn(true);
        assertThatThrownBy(() -> managementService.createRegion(req))
            .isInstanceOf(ConflictException.class);
    }

    @Test
    @DisplayName("setMaintenanceMode toggles status and persists")
    void testSetMaintenanceMode() {
        when(regionRepository.findById(1L)).thenReturn(Optional.of(sampleRegion));
        when(regionRepository.save(any(DeploymentRegion.class))).thenAnswer(inv -> inv.getArgument(0));

        RegionResponse resp = managementService.setMaintenanceMode(1L, true);
        assertThat(resp.getStatus()).isEqualTo(RegionStatus.MAINTENANCE);

        resp = managementService.setMaintenanceMode(1L, false);
        assertThat(resp.getStatus()).isEqualTo(RegionStatus.ACTIVE);
    }

    @Test
    @DisplayName("getRegionCapacity returns headroom and admission flag")
    void testGetRegionCapacity() {
        when(regionRepository.findById(1L)).thenReturn(Optional.of(sampleRegion));

        RegionCapacityResponse cap = managementService.getRegionCapacity(1L);
        assertThat(cap.getMaxRpsCapacity()).isEqualTo(5000.0);
        assertThat(cap.getCurrentRps()).isEqualTo(100.0);
        assertThat(cap.getAvailableRps()).isEqualTo(4900.0);
        assertThat(cap.isCanAcceptTraffic()).isTrue();
    }
}
