package com.smartlb.smartlb_ai.service.health;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.service.TargetSecurityValidator;
import com.smartlb.smartlb_ai.service.state.BackendRuntimeState;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service that manages active health probes for registered backend servers.
 * Periodically probes enabled servers using HTTP and updates runtime and persistent health states.
 */
@Service
@Slf4j
public class HealthCheckService {

    private final SmartLbProperties properties;
    private final BackendServerRepository backendServerRepository;
    private final BackendStateTracker backendStateTracker;
    private final TargetSecurityValidator targetSecurityValidator;
    private final com.smartlb.smartlb_ai.repository.HealthTransitionEventRepository healthTransitionEventRepository;

    public HealthCheckService(
        SmartLbProperties properties,
        BackendServerRepository backendServerRepository,
        BackendStateTracker backendStateTracker,
        TargetSecurityValidator targetSecurityValidator,
        com.smartlb.smartlb_ai.repository.HealthTransitionEventRepository healthTransitionEventRepository
    ) {
        this.properties = properties;
        this.backendServerRepository = backendServerRepository;
        this.backendStateTracker = backendStateTracker;
        this.targetSecurityValidator = targetSecurityValidator;
        this.healthTransitionEventRepository = healthTransitionEventRepository;
    }

    private HttpClient httpClient;
    private final Set<Long> inFlightProbes = ConcurrentHashMap.newKeySet();

    @PostConstruct
    public void init() {
        int connectTimeout = properties.getHealthCheck().getConnectTimeoutMs();
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(connectTimeout > 0 ? connectTimeout : 2000))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    }

    /**
     * Scheduled task to probe all enabled backend servers.
     * Controlled by smartlb.health-check.enabled and smartlb.health-check.interval-ms.
     */
    @Scheduled(
        fixedDelayString = "${smartlb.health-check.interval-ms:10000}",
        initialDelayString = "${smartlb.health-check.initial-delay-ms:2000}"
    )
    public void runHealthChecks() {
        if (!properties.getHealthCheck().isEnabled()) {
            return;
        }

        List<BackendServer> enabledServers = backendServerRepository.findByEnabledTrueWithWebsiteAndTenant();
        if (enabledServers == null || enabledServers.isEmpty()) {
            enabledServers = backendServerRepository.findByEnabledTrue();
        }
        if (enabledServers == null || enabledServers.isEmpty()) {
            return;
        }

        log.debug("Starting health check round for {} enabled backend servers", enabledServers.size());
        for (BackendServer server : enabledServers) {
            checkServerAsyncOrSync(server);
        }
    }

    public void checkServer(BackendServer server) {
        checkServerAsyncOrSync(server);
    }

    /**
     * Probe a single backend server safely.
     * Prevents overlapping probes for the same server.
     */
    public void checkServerAsyncOrSync(BackendServer server) {
        if (server == null || server.getId() == null) {
            return;
        }

        // Prevent overlapping probes for the same backend
        if (!inFlightProbes.add(server.getId())) {
            log.debug("Skipping health probe for server {} (id={}): probe already in flight", server.getName(), server.getId());
            return;
        }

        try {
            HealthCheckResult result = probeServer(server);
            handleProbeResult(server, result);
        } catch (Exception e) {
            log.error("Unexpected error probing server {} (id={}): {}", server.getName(), server.getId(), e.getMessage());
            handleProbeResult(server, new HealthCheckResult(false, -1, -1, "Exception: " + e.getMessage()));
        } finally {
            inFlightProbes.remove(server.getId());
        }
    }

    /**
     * Executes the actual HTTP probe against the backend server.
     *
     * @param server target backend
     * @return HealthCheckResult with outcome, HTTP status, latency, and error message
     */
    public HealthCheckResult probeServer(BackendServer server) {
        if (server == null || server.getHost() == null || server.getPort() == null) {
            return new HealthCheckResult(false, -1, -1, "Invalid server target configuration");
        }

        // Enforce SSRF validation
        if (!targetSecurityValidator.isHealthCheckTargetAllowed(server.getHost(), server.getPort())) {
            log.warn("Health check destination blocked by security validator: {}:{}", server.getHost(), server.getPort());
            return new HealthCheckResult(false, -1, -1, "Destination blocked by SSRF / security validator");
        }

        String healthPath = properties.getHealthCheck().getPath();
        if (healthPath == null || healthPath.isBlank()) {
            healthPath = "/health";
        }
        if (!healthPath.startsWith("/")) {
            healthPath = "/" + healthPath;
        }

        // Scheme: use http by default
        String scheme = "http";
        if (server.getPort() == 443) {
            scheme = "https";
        }

        String uriString = String.format("%s://%s:%d%s", scheme, server.getHost(), server.getPort(), healthPath);
        URI uri;
        try {
            uri = URI.create(uriString);
        } catch (Exception e) {
            return HealthCheckResult.failure(-1, -1, "Invalid URI syntax: " + e.getMessage());
        }

        int responseTimeout = properties.getHealthCheck().getResponseTimeoutMs();
        HttpRequest request = HttpRequest.newBuilder()
            .uri(uri)
            .timeout(Duration.ofMillis(responseTimeout > 0 ? responseTimeout : 3000))
            .header("User-Agent", "SmartLB-HealthCheck/1.0")
            .header("Accept", "*/*")
            .GET()
            .build();

        long startTime = System.currentTimeMillis();
        try {
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            long latency = System.currentTimeMillis() - startTime;
            int statusCode = response.statusCode();

            // Consider 2xx and 3xx status codes healthy
            boolean healthy = (statusCode >= 200 && statusCode < 400);
            return healthy ? HealthCheckResult.success(latency, statusCode)
                           : HealthCheckResult.failure(latency, statusCode, "HTTP status " + statusCode);
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - startTime;
            return HealthCheckResult.failure(latency, -1, e.getMessage());
        }
    }

    /**
     * Updates in-memory runtime state and persists database transitions when thresholds are reached.
     */
    @Transactional
    public void handleProbeResult(BackendServer server, HealthCheckResult result) {
        BackendRuntimeState state = backendStateTracker.getOrCreate(server);
        int failureThreshold = properties.getHealthCheck().getFailureThreshold();
        int recoveryThreshold = properties.getHealthCheck().getRecoveryThreshold();

        boolean transitioned;
        if (result.successful()) {
            transitioned = state.recordSuccess(result.responseTimeMs(), recoveryThreshold);
            log.debug("Health probe succeeded for backend {} (id={}): status={}, latency={}ms",
                server.getName(), server.getId(), result.statusCode(), result.responseTimeMs());
        } else {
            transitioned = state.recordFailure(failureThreshold);
            log.warn("Health probe failed for backend {} (id={}): error={}, consecutiveFailures={}",
                server.getName(), server.getId(), result.errorMessage(), state.getConsecutiveFailures().get());
        }

        // If status changed (or if this is the first check for an UNKNOWN server), persist to DB
        HealthStatus newStatus = state.getHealthStatus();
        if (transitioned || server.getHealthStatus() != newStatus) {
            persistHealthStatus(server.getId(), newStatus);
        }
    }

    private void persistHealthStatus(Long serverId, HealthStatus newStatus) {
        try {
            java.util.Optional<BackendServer> optionalEntity = backendServerRepository.findByIdWithWebsiteAndTenant(serverId);
            if (optionalEntity.isEmpty()) {
                optionalEntity = backendServerRepository.findById(serverId);
            }
            optionalEntity.ifPresent(entity -> {
                HealthStatus oldStatus = entity.getHealthStatus();
                entity.setHealthStatus(newStatus);
                entity.setLastHealthCheckAt(Instant.now());
                backendServerRepository.save(entity);
                log.info("Backend server {} (id={}) transitioned to health status: {}",
                    entity.getName(), entity.getId(), newStatus);

                if (oldStatus != newStatus && entity.getWebsite() != null && entity.getWebsite().getTenant() != null) {
                    try {
                        healthTransitionEventRepository.save(com.smartlb.smartlb_ai.entity.HealthTransitionEvent.builder()
                            .tenantId(entity.getWebsite().getTenant().getId())
                            .websiteId(entity.getWebsite().getId())
                            .backendId(entity.getId())
                            .backendName(entity.getName())
                            .previousStatus(oldStatus)
                            .newStatus(newStatus)
                            .reason("Active health probe threshold reached")
                            .timestamp(Instant.now())
                            .build());
                    } catch (Exception ex) {
                        log.error("Failed to record health transition event: {}", ex.getMessage());
                    }
                }
            });
        } catch (Exception e) {
            log.error("Failed to persist updated health status for server id={}: {}", serverId, e.getMessage());
        }
    }

    @PreDestroy
    public void shutdown() {
        inFlightProbes.clear();
    }
}
