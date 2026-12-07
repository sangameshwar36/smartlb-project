package com.smartlb.smartlb_ai.service.infrastructure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread-safe simulation container adapter for development, testing, and environments
 * where a privileged Docker Engine daemon is unavailable.
 */
@Component("simulationContainerAdapter")
public class SimulationContainerAdapter implements ContainerInfrastructureAdapter {

    private static final Logger log = LoggerFactory.getLogger(SimulationContainerAdapter.class);

    private final ConcurrentHashMap<String, ContainerInstance> instances = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Boolean> healthOverrides = new ConcurrentHashMap<>();
    private final AtomicInteger nextPort = new AtomicInteger(9001);
    private final AtomicBoolean simulateStartupFailure = new AtomicBoolean(false);

    @Override
    public List<ContainerInstance> listInstances(Long websiteId) {
        if (websiteId == null) {
            return Collections.emptyList();
        }
        return instances.values().stream()
            .filter(inst -> websiteId.equals(inst.websiteId()) && "RUNNING".equals(inst.status()))
            .sorted(Comparator.comparing(ContainerInstance::createdAt))
            .toList();
    }

    @Override
    public ContainerInstance createAndStartInstance(Long websiteId, String instanceName, int port) {
        if (simulateStartupFailure.get()) {
            log.warn("SimulationContainerAdapter: Injected startup failure for websiteId={}", websiteId);
            throw new RuntimeException("Simulated container startup failure: resource exhausted or image pull failure");
        }

        int assignedPort = port > 0 ? port : nextPort.getAndIncrement();
        String containerId = "sim-" + websiteId + "-" + UUID.randomUUID().toString().substring(0, 8);
        String safeName = (instanceName != null && !instanceName.isBlank())
            ? instanceName.trim()
            : "backend-" + websiteId + "-" + assignedPort;

        ContainerInstance instance = new ContainerInstance(
            containerId,
            websiteId,
            safeName,
            "127.0.0.1",
            assignedPort,
            "RUNNING",
            Instant.now()
        );

        instances.put(containerId, instance);
        healthOverrides.put(containerId, Boolean.TRUE);

        log.info("SimulationContainerAdapter: Started container {} on 127.0.0.1:{} for websiteId={}",
            containerId, assignedPort, websiteId);

        return instance;
    }

    @Override
    public boolean stopAndRemoveInstance(Long websiteId, String containerId) {
        if (containerId == null) {
            return false;
        }
        ContainerInstance instance = instances.get(containerId);
        if (instance != null) {
            if (websiteId != null && !websiteId.equals(instance.websiteId())) {
                log.warn("SimulationContainerAdapter: Refused container removal due to website mismatch (expected={}, actual={})",
                    websiteId, instance.websiteId());
                return false;
            }
            instances.remove(containerId);
            healthOverrides.remove(containerId);
            log.info("SimulationContainerAdapter: Stopped and removed container {}", containerId);
            return true;
        }
        return false;
    }

    @Override
    public boolean isContainerHealthy(Long websiteId, String containerId) {
        if (containerId == null) {
            return false;
        }
        ContainerInstance instance = instances.get(containerId);
        if (instance == null || !"RUNNING".equals(instance.status())) {
            return false;
        }
        return healthOverrides.getOrDefault(containerId, Boolean.TRUE);
    }

    @Override
    public String getAdapterType() {
        return "simulation";
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    // --- Test & Simulation Hooks ---

    public void setSimulateStartupFailure(boolean failure) {
        this.simulateStartupFailure.set(failure);
    }

    public void setContainerHealth(String containerId, boolean healthy) {
        healthOverrides.put(containerId, healthy);
    }

    public void clear() {
        instances.clear();
        healthOverrides.clear();
        simulateStartupFailure.set(false);
    }
}
