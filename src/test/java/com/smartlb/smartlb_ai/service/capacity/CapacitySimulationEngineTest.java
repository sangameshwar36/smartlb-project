package com.smartlb.smartlb_ai.service.capacity;

import com.smartlb.smartlb_ai.dto.capacity.CapacityForecastResponse;
import com.smartlb.smartlb_ai.dto.capacity.SimulationRequest;
import com.smartlb.smartlb_ai.dto.capacity.SimulationResultResponse;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.*;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.capacity.provider.AwsProviderAdapter;
import com.smartlb.smartlb_ai.service.capacity.provider.AzureProviderAdapter;
import com.smartlb.smartlb_ai.service.capacity.provider.CloudProviderFactory;
import com.smartlb.smartlb_ai.service.capacity.provider.GcpProviderAdapter;
import com.smartlb.smartlb_ai.service.capacity.provider.SelfHostedProviderAdapter;
import com.smartlb.smartlb_ai.service.state.BackendRuntimeState;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("CapacitySimulationEngine Unit Tests")
class CapacitySimulationEngineTest {

    @Mock private CapacityPlanningEngine capacityPlanningEngine;
    @Mock private BackendServerRepository backendServerRepository;
    @Mock private WebsiteRepository websiteRepository;
    @Mock private BackendStateTracker backendStateTracker;

    private CapacitySimulationEngine simulationEngine;
    private Website testWebsite;

    @BeforeEach
    void setUp() {
        SelfHostedProviderAdapter selfHosted = new SelfHostedProviderAdapter();
        CloudProviderFactory providerFactory = new CloudProviderFactory(
            List.of(new AwsProviderAdapter(), new AzureProviderAdapter(), new GcpProviderAdapter(), selfHosted),
            selfHosted
        );
        simulationEngine = new CapacitySimulationEngine(
            capacityPlanningEngine,
            websiteRepository,
            backendServerRepository,
            backendStateTracker,
            providerFactory
        );

        testWebsite = new Website();
        testWebsite.setId(100L);
        testWebsite.setDomain("store.smartlb.io");
    }

    @Test
    @DisplayName("Simulates traffic growth without mutating real state")
    void simulateTrafficSurge_EvaluatesHeadroomAndCostDelta() {
        when(websiteRepository.findById(100L)).thenReturn(Optional.of(testWebsite));

        BackendServer b1 = BackendServer.builder().id(1L).host("b1").port(8081).enabled(true).weight(100).build();
        BackendServer b2 = BackendServer.builder().id(2L).host("b2").port(8082).enabled(true).weight(100).build();
        BackendServer b3 = BackendServer.builder().id(3L).host("b3").port(8083).enabled(true).weight(100).build();
        when(backendServerRepository.findByWebsiteId(100L)).thenReturn(List.of(b1, b2, b3));

        BackendRuntimeState state = new BackendRuntimeState(1L, HealthStatus.HEALTHY);
        when(backendStateTracker.getOrCreate(any())).thenReturn(state);

        CapacityForecastResponse baseline = CapacityForecastResponse.builder()
            .websiteId(100L)
            .peakDemandRps(50.0)
            .expectedDemandRps(30.0)
            .currentHealthyInstances(3)
            .measuredAvailableCapacityRps(450.0)
            .capacityHeadroomPercent(66.67)
            .build();
        when(capacityPlanningEngine.forecastCapacity(eq(100L), any())).thenReturn(baseline);

        SimulationRequest request = SimulationRequest.builder()
            .websiteId(100L)
            .scenarioType(SimulationScenarioType.TRAFFIC_GROWTH)
            .trafficMultiplier(2.0)
            .targetCloudProvider(CloudProvider.AWS)
            .build();

        SimulationResultResponse result = simulationEngine.runSimulation(request);

        assertThat(result).isNotNull();
        assertThat(result.scenarioType()).isEqualTo(SimulationScenarioType.TRAFFIC_GROWTH);
        assertThat(result.projectedDemandRps()).isGreaterThan(0.0);
        assertThat(result.projectedHeadroomPercent()).isLessThan(100.0);
        assertThat(result.expectedScalingActions()).contains("scale UP");
    }

    @Test
    @DisplayName("Simulates replica failure reducing available headroom")
    void simulateReplicaFailure_ReducesHeadroom() {
        when(websiteRepository.findById(100L)).thenReturn(Optional.of(testWebsite));

        BackendServer b1 = BackendServer.builder().id(1L).host("b1").port(8081).enabled(true).weight(100).build();
        BackendServer b2 = BackendServer.builder().id(2L).host("b2").port(8082).enabled(true).weight(100).build();
        when(backendServerRepository.findByWebsiteId(100L)).thenReturn(List.of(b1, b2));

        BackendRuntimeState state = new BackendRuntimeState(1L, HealthStatus.HEALTHY);
        when(backendStateTracker.getOrCreate(any())).thenReturn(state);

        CapacityForecastResponse baseline = CapacityForecastResponse.builder()
            .websiteId(100L)
            .peakDemandRps(50.0)
            .expectedDemandRps(30.0)
            .currentHealthyInstances(3)
            .measuredAvailableCapacityRps(450.0)
            .capacityHeadroomPercent(66.67)
            .build();
        when(capacityPlanningEngine.forecastCapacity(eq(100L), any())).thenReturn(baseline);

        SimulationRequest request = SimulationRequest.builder()
            .websiteId(100L)
            .scenarioType(SimulationScenarioType.BACKEND_FAILURE)
            .simulatedFailedBackendsCount(1)
            .targetCloudProvider(CloudProvider.AWS)
            .build();

        SimulationResultResponse result = simulationEngine.runSimulation(request);

        assertThat(result.projectedCapacityRps()).isLessThan(result.baselineCapacityRps());
        assertThat(result.expectedScalingActions()).contains("Circuit breakers isolate");
    }
}
