package com.smartlb.smartlb_ai.service.infrastructure;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Adapter provider that resolves the active {@link ContainerInfrastructureAdapter}
 * based on configuration properties and host capability.
 */
@Component
@Primary
public class ContainerAdapterProvider implements ContainerInfrastructureAdapter {

    private static final Logger log = LoggerFactory.getLogger(ContainerAdapterProvider.class);

    private final SmartLbProperties properties;
    private final SimulationContainerAdapter simulationAdapter;
    private final DockerEngineAdapter dockerAdapter;

    public ContainerAdapterProvider(
        SmartLbProperties properties,
        SimulationContainerAdapter simulationAdapter,
        DockerEngineAdapter dockerAdapter
    ) {
        this.properties = properties;
        this.simulationAdapter = simulationAdapter;
        this.dockerAdapter = dockerAdapter;
    }

    public ContainerInfrastructureAdapter getActiveAdapter() {
        String preferred = properties.getScaling().getAdapter();
        if ("docker".equalsIgnoreCase(preferred)) {
            if (dockerAdapter.isAvailable()) {
                return dockerAdapter;
            }
            log.info("Docker adapter requested but Docker Engine is not available on this host. Falling back safely to Simulation adapter.");
        }
        return simulationAdapter;
    }

    @Override
    public List<ContainerInstance> listInstances(Long websiteId) {
        return getActiveAdapter().listInstances(websiteId);
    }

    @Override
    public ContainerInstance createAndStartInstance(Long websiteId, String instanceName, int port) {
        return getActiveAdapter().createAndStartInstance(websiteId, instanceName, port);
    }

    @Override
    public boolean stopAndRemoveInstance(Long websiteId, String containerId) {
        return getActiveAdapter().stopAndRemoveInstance(websiteId, containerId);
    }

    @Override
    public boolean isContainerHealthy(Long websiteId, String containerId) {
        return getActiveAdapter().isContainerHealthy(websiteId, containerId);
    }

    @Override
    public String getAdapterType() {
        return getActiveAdapter().getAdapterType();
    }

    @Override
    public boolean isAvailable() {
        return getActiveAdapter().isAvailable();
    }
}
