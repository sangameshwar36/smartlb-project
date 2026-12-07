package com.smartlb.smartlb_ai.service.capacity;

import com.smartlb.smartlb_ai.dto.capacity.InfrastructureOverviewResponse;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.InfrastructureResource;
import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.enums.InfrastructureResourceType;
import com.smartlb.smartlb_ai.enums.ResourceStatus;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.InfrastructureResourceRepository;
import com.smartlb.smartlb_ai.service.infrastructure.ContainerInfrastructureAdapter;
import com.smartlb.smartlb_ai.service.state.BackendRuntimeState;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("InfrastructureInventoryService Unit Tests")
class InfrastructureInventoryServiceTest {

    @Mock private InfrastructureResourceRepository resourceRepository;
    @Mock private BackendServerRepository backendServerRepository;
    @Mock private BackendStateTracker backendStateTracker;
    @Mock private ContainerInfrastructureAdapter containerAdapter;

    @InjectMocks
    private InfrastructureInventoryService inventoryService;

    @Test
    @DisplayName("Aggregates overview and identifies stale telemetry resources")
    void getOverview_DetectsStaleTelemetry() {
        Long tenantId = 1L;

        InfrastructureResource fresh = InfrastructureResource.builder()
            .resourceUuid("res-fresh")
            .tenantId(tenantId)
            .name("web-1")
            .resourceType(InfrastructureResourceType.CONTAINER)
            .provider(CloudProvider.AWS)
            .region("us-east-1")
            .status(ResourceStatus.ACTIVE)
            .allocatedCpuCores(2.0)
            .allocatedMemoryMb(4096L)
            .allocatedStorageGb(20L)
            .observedCpuPercent(25.0)
            .observedMemoryPercent(35.0)
            .lastObservedAt(Instant.now())
            .build();

        InfrastructureResource stale = InfrastructureResource.builder()
            .resourceUuid("res-stale")
            .tenantId(tenantId)
            .name("web-2")
            .resourceType(InfrastructureResourceType.CONTAINER)
            .provider(CloudProvider.AWS)
            .region("us-east-1")
            .status(ResourceStatus.STALE_TELEMETRY)
            .allocatedCpuCores(2.0)
            .allocatedMemoryMb(4096L)
            .allocatedStorageGb(20L)
            .observedCpuPercent(10.0)
            .observedMemoryPercent(20.0)
            .lastObservedAt(Instant.now().minusSeconds(600)) // 10 minutes old
            .build();

        when(resourceRepository.findByTenantId(tenantId)).thenReturn(List.of(fresh, stale));

        InfrastructureOverviewResponse overview = inventoryService.getOverview(tenantId);

        assertThat(overview).isNotNull();
        assertThat(overview.totalRegisteredResources()).isEqualTo(2);
        assertThat(overview.activeResources()).isEqualTo(1);
        assertThat(overview.staleTelemetryResources()).isEqualTo(1);
        assertThat(overview.allocatedCpuCores()).isEqualTo(4.0);
        assertThat(overview.allocatedMemoryMb()).isEqualTo(8192L);
        assertThat(overview.staleTelemetryWarnings()).isNotEmpty();
    }
}
