package com.smartlb.smartlb_ai.service.infrastructure;

import java.util.List;

/**
 * Abstraction layer decoupling the auto-scaling engine from specific container runtimes
 * (Docker Engine, Kubernetes, Podman, or Simulation).
 */
public interface ContainerInfrastructureAdapter {

    /**
     * List all running instances for a website.
     */
    List<ContainerInstance> listInstances(Long websiteId);

    /**
     * Create and start a new container replica for a website on a given host/port.
     */
    ContainerInstance createAndStartInstance(Long websiteId, String instanceName, int port);

    /**
     * Safely stop and delete a container instance.
     */
    boolean stopAndRemoveInstance(Long websiteId, String containerId);

    /**
     * Check if the container instance is running and healthy.
     */
    boolean isContainerHealthy(Long websiteId, String containerId);

    /**
     * Return the adapter runtime type (e.g. "simulation", "docker").
     */
    String getAdapterType();

    /**
     * Check whether this adapter is operational in the current deployment environment.
     */
    boolean isAvailable();
}
