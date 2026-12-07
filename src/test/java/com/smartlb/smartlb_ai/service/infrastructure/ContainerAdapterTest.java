package com.smartlb.smartlb_ai.service.infrastructure;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Container Infrastructure Adapter Unit Tests")
class ContainerAdapterTest {

    private SimulationContainerAdapter simulationAdapter;
    private DockerEngineAdapter dockerAdapter;
    private ContainerAdapterProvider provider;
    private SmartLbProperties properties;

    @BeforeEach
    void setUp() {
        simulationAdapter = new SimulationContainerAdapter();
        simulationAdapter.clear();
        dockerAdapter = new DockerEngineAdapter();
        properties = new SmartLbProperties();
        provider = new ContainerAdapterProvider(properties, simulationAdapter, dockerAdapter);
    }

    @Test
    @DisplayName("Should successfully create and track container instances in simulation mode")
    void testCreateAndTrackInstances() {
        ContainerInstance instance = simulationAdapter.createAndStartInstance(10L, "test-instance-1", 9050);

        assertThat(instance).isNotNull();
        assertThat(instance.websiteId()).isEqualTo(10L);
        assertThat(instance.name()).isEqualTo("test-instance-1");
        assertThat(instance.port()).isEqualTo(9050);
        assertThat(instance.status()).isEqualTo("RUNNING");

        List<ContainerInstance> list = simulationAdapter.listInstances(10L);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).containerId()).isEqualTo(instance.containerId());
        assertThat(simulationAdapter.isContainerHealthy(10L, instance.containerId())).isTrue();
    }

    @Test
    @DisplayName("Should support health override simulation for testing")
    void testHealthOverride() {
        ContainerInstance instance = simulationAdapter.createAndStartInstance(10L, "test-inst", 9051);
        assertThat(simulationAdapter.isContainerHealthy(10L, instance.containerId())).isTrue();

        simulationAdapter.setContainerHealth(instance.containerId(), false);
        assertThat(simulationAdapter.isContainerHealthy(10L, instance.containerId())).isFalse();
    }

    @Test
    @DisplayName("Should simulate startup failure when failure injection is enabled")
    void testStartupFailureSimulation() {
        simulationAdapter.setSimulateStartupFailure(true);

        assertThatThrownBy(() -> simulationAdapter.createAndStartInstance(10L, "fail-inst", 9052))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("Simulated container startup failure");
    }

    @Test
    @DisplayName("Should stop and remove container instance safely")
    void testStopAndRemoveInstance() {
        ContainerInstance instance = simulationAdapter.createAndStartInstance(10L, "removable-inst", 9053);
        assertThat(simulationAdapter.listInstances(10L)).hasSize(1);

        // Mismatched websiteId should be rejected
        boolean removedWrongWebsite = simulationAdapter.stopAndRemoveInstance(99L, instance.containerId());
        assertThat(removedWrongWebsite).isFalse();
        assertThat(simulationAdapter.listInstances(10L)).hasSize(1);

        // Correct websiteId removes instance
        boolean removed = simulationAdapter.stopAndRemoveInstance(10L, instance.containerId());
        assertThat(removed).isTrue();
        assertThat(simulationAdapter.listInstances(10L)).isEmpty();
    }

    @Test
    @DisplayName("Provider should resolve simulation adapter by default and fall back if docker unavailable")
    void testProviderResolution() {
        properties.getScaling().setAdapter("simulation");
        assertThat(provider.getAdapterType()).isEqualTo("simulation");
        assertThat(provider.isAvailable()).isTrue();

        properties.getScaling().setAdapter("docker");
        // On this host without Docker daemon socket, it should safely fall back to simulation
        if (!dockerAdapter.isAvailable()) {
            assertThat(provider.getActiveAdapter().getAdapterType()).isEqualTo("simulation");
        }
    }
}
