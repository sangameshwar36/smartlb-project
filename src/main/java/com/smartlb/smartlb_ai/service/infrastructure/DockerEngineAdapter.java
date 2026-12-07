package com.smartlb.smartlb_ai.service.infrastructure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.File;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Docker Engine infrastructure adapter communicating with a local Docker daemon
 * when available. Falls back gracefully with strict security constraints:
 * - No user-supplied command execution
 * - No arbitrary volume mounts or privileged flags
 * - Strict resource naming and port validation
 */
@Component("dockerEngineAdapter")
public class DockerEngineAdapter implements ContainerInfrastructureAdapter {

    private static final Logger log = LoggerFactory.getLogger(DockerEngineAdapter.class);

    private static final String DEFAULT_DOCKER_SOCKET = "/var/run/docker.sock";
    private static final String DEFAULT_IMAGE = "smartlb-upstream-sample:latest";
    private static final int COMMAND_TIMEOUT_SECONDS = 5;

    private final ConcurrentHashMap<String, ContainerInstance> managedContainers = new ConcurrentHashMap<>();

    @Override
    public boolean isAvailable() {
        String dockerHost = System.getenv("DOCKER_HOST");
        if (dockerHost != null && !dockerHost.isBlank()) {
            return true;
        }
        File socketFile = new File(DEFAULT_DOCKER_SOCKET);
        return socketFile.exists() && socketFile.canRead();
    }

    @Override
    public List<ContainerInstance> listInstances(Long websiteId) {
        if (!isAvailable() || websiteId == null) {
            return Collections.emptyList();
        }
        return managedContainers.values().stream()
            .filter(c -> websiteId.equals(c.websiteId()) && "RUNNING".equals(c.status()))
            .sorted(Comparator.comparing(ContainerInstance::createdAt))
            .toList();
    }

    @Override
    public ContainerInstance createAndStartInstance(Long websiteId, String instanceName, int port) {
        if (!isAvailable()) {
            log.warn("Docker daemon unavailable. Cannot create real container for websiteId={}", websiteId);
            throw new IllegalStateException("Docker daemon socket not accessible at " + DEFAULT_DOCKER_SOCKET);
        }

        // Strict sanitization: instanceName cannot contain shell metacharacters
        String safeName = "smartlb-w" + websiteId + "-p" + port + "-" + System.currentTimeMillis();
        int safePort = (port >= 1024 && port <= 65535) ? port : 8080;

        try {
            // Safe bounded execution using ProcessBuilder (never bash -c with user input)
            ProcessBuilder pb = new ProcessBuilder(
                "docker", "run", "-d",
                "--name", safeName,
                "-p", safePort + ":8080",
                "--label", "smartlb.websiteId=" + websiteId,
                DEFAULT_IMAGE
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();
            boolean completed = process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS);

            if (!completed) {
                process.destroyForcibly();
                throw new RuntimeException("Docker run timed out after " + COMMAND_TIMEOUT_SECONDS + " seconds");
            }

            if (process.exitValue() != 0) {
                throw new RuntimeException("Docker run exited with error code " + process.exitValue());
            }

            String containerId = "docker-" + safeName;
            ContainerInstance instance = new ContainerInstance(
                containerId,
                websiteId,
                safeName,
                "127.0.0.1",
                safePort,
                "RUNNING",
                Instant.now()
            );

            managedContainers.put(containerId, instance);
            log.info("Docker container {} started successfully on port {}", containerId, safePort);
            return instance;

        } catch (Exception e) {
            log.error("Failed to start Docker container for websiteId={}: {}", websiteId, e.getMessage());
            throw new RuntimeException("Docker startup failure: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean stopAndRemoveInstance(Long websiteId, String containerId) {
        if (!isAvailable() || containerId == null) {
            return false;
        }

        ContainerInstance instance = managedContainers.get(containerId);
        if (instance != null && websiteId != null && !websiteId.equals(instance.websiteId())) {
            log.warn("DockerAdapter: Website ID mismatch during removal of container {}", containerId);
            return false;
        }

        String containerName = instance != null ? instance.name() : containerId.replace("docker-", "");
        try {
            ProcessBuilder pb = new ProcessBuilder("docker", "rm", "-f", containerName);
            Process process = pb.start();
            boolean completed = process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!completed) {
                process.destroyForcibly();
                return false;
            }
            managedContainers.remove(containerId);
            return process.exitValue() == 0;
        } catch (Exception e) {
            log.error("Failed to stop and remove Docker container {}: {}", containerId, e.getMessage());
            return false;
        }
    }

    @Override
    public boolean isContainerHealthy(Long websiteId, String containerId) {
        if (!isAvailable() || containerId == null) {
            return false;
        }
        ContainerInstance instance = managedContainers.get(containerId);
        return instance != null && "RUNNING".equals(instance.status());
    }

    @Override
    public String getAdapterType() {
        return "docker";
    }
}
