package com.smartlb.smartlb_ai.service.scaling;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionResponse;
import com.smartlb.smartlb_ai.dto.scaling.ScalingDecision;
import com.smartlb.smartlb_ai.dto.scaling.ScalingExecutionResult;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.ScalingEvent;
import com.smartlb.smartlb_ai.entity.ScalingPolicy;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.ScalingDecisionType;
import com.smartlb.smartlb_ai.enums.ScalingOperationStatus;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.ScalingEventRepository;
import com.smartlb.smartlb_ai.repository.ScalingPolicyRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.infrastructure.ContainerInfrastructureAdapter;
import com.smartlb.smartlb_ai.service.infrastructure.ContainerInstance;
import com.smartlb.smartlb_ai.service.ml.WorkloadPredictionService;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import com.smartlb.smartlb_ai.service.telemetry.TelemetryCollectorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Orchestration controller executing safe auto-scaling operations.
 * Implements concurrency locking per website, graceful traffic draining,
 * health verification before traffic eligibility, and strict audit logging.
 */
@Service
public class ScalingOrchestrationService {

    private static final Logger log = LoggerFactory.getLogger(ScalingOrchestrationService.class);

    private final SmartLbProperties properties;
    private final WebsiteRepository websiteRepository;
    private final BackendServerRepository backendServerRepository;
    private final ScalingPolicyRepository scalingPolicyRepository;
    private final ScalingEventRepository scalingEventRepository;
    private final ScalingDecisionEngine decisionEngine;
    private final ContainerInfrastructureAdapter containerAdapter;
    private final BackendStateTracker backendStateTracker;
    private final TelemetryCollectorService telemetryCollectorService;
    private final WorkloadPredictionService workloadPredictionService;

    private final ConcurrentHashMap<Long, ReentrantLock> websiteLocks = new ConcurrentHashMap<>();

    public ScalingOrchestrationService(
        SmartLbProperties properties,
        WebsiteRepository websiteRepository,
        BackendServerRepository backendServerRepository,
        ScalingPolicyRepository scalingPolicyRepository,
        ScalingEventRepository scalingEventRepository,
        ScalingDecisionEngine decisionEngine,
        ContainerInfrastructureAdapter containerAdapter,
        BackendStateTracker backendStateTracker,
        TelemetryCollectorService telemetryCollectorService,
        WorkloadPredictionService workloadPredictionService
    ) {
        this.properties = properties;
        this.websiteRepository = websiteRepository;
        this.backendServerRepository = backendServerRepository;
        this.scalingPolicyRepository = scalingPolicyRepository;
        this.scalingEventRepository = scalingEventRepository;
        this.decisionEngine = decisionEngine;
        this.containerAdapter = containerAdapter;
        this.backendStateTracker = backendStateTracker;
        this.telemetryCollectorService = telemetryCollectorService;
        this.workloadPredictionService = workloadPredictionService;
    }

    /**
     * Evaluates auto-scaling conditions and safely executes scale-up or scale-down for a website.
     */
    public ScalingExecutionResult evaluateAndScale(Long websiteId) {
        if (!properties.getScaling().isEnabled() || websiteId == null) {
            return new ScalingExecutionResult(
                websiteId,
                ScalingDecision.noAction(0, "Auto-scaling is globally disabled or invalid websiteId"),
                ScalingOperationStatus.CANCELLED,
                0, 0, "Scaling disabled", Instant.now()
            );
        }

        ReentrantLock lock = websiteLocks.computeIfAbsent(websiteId, id -> new ReentrantLock());
        if (!lock.tryLock()) {
            log.debug("Scaling evaluation skipped: already in progress for websiteId={}", websiteId);
            return new ScalingExecutionResult(
                websiteId,
                ScalingDecision.noAction(0, "Concurrent evaluation lock active"),
                ScalingOperationStatus.CANCELLED,
                0, 0, "Concurrent evaluation lock active", Instant.now()
            );
        }

        try {
            return doEvaluateAndScale(websiteId);
        } finally {
            lock.unlock();
        }
    }

    private ScalingExecutionResult doEvaluateAndScale(Long websiteId) {
        Optional<Website> websiteOpt = websiteRepository.findById(websiteId);
        if (websiteOpt.isEmpty() || websiteOpt.get().getStatus() != WebsiteStatus.ACTIVE) {
            return new ScalingExecutionResult(
                websiteId,
                ScalingDecision.noAction(0, "Website not found or inactive"),
                ScalingOperationStatus.CANCELLED,
                0, 0, "Website inactive", Instant.now()
            );
        }

        Website website = websiteOpt.get();
        Optional<ScalingPolicy> policyOpt = scalingPolicyRepository.findByWebsite(website);
        if (policyOpt.isEmpty()) {
            return new ScalingExecutionResult(
                websiteId,
                ScalingDecision.noAction(0, "No scaling policy configured for website"),
                ScalingOperationStatus.CANCELLED,
                0, 0, "No scaling policy configured", Instant.now()
            );
        }

        ScalingPolicy policy = policyOpt.get();
        List<BackendServer> servers = backendServerRepository.findByWebsite(website);
        List<BackendServer> healthyServers = servers.stream()
            .filter(s -> s.isEnabled() && s.getHealthStatus() == HealthStatus.HEALTHY)
            .toList();

        int healthyCount = healthyServers.size();
        int activeRequests = servers.stream()
            .mapToInt(s -> backendStateTracker.contains(s.getId()) ? backendStateTracker.getActiveRequests(s.getId()) : 0)
            .sum();

        // 1. Gather workload metrics
        double observedRps = 0.0;
        double avgLatency = 0.0;
        double errorRate = 0.0;
        boolean metricsAvailable = true;

        for (BackendServer s : servers) {
            var activeAccumulator = telemetryCollectorService.getActiveAccumulator(
                website.getTenant().getId(), website.getId(), s.getId()
            );
            if (activeAccumulator.isPresent()) {
                var acc = activeAccumulator.get();
                long total = acc.getTotalRequests().get();
                if (total > 0) {
                    observedRps += (double) total / 10.0; // 10s window
                    avgLatency = Math.max(avgLatency, (double) acc.getLatencySumMs().get() / total);
                }
            }
        }

        // 2. Gather latest valid workload prediction
        WorkloadPredictionResponse prediction = workloadPredictionService
            .getLatestPrediction(website.getTenant().getId(), websiteId)
            .orElse(null);

        // 3. Evaluate decision through deterministic engine
        ScalingEvaluationContext context = ScalingEvaluationContext.builder()
            .policy(policy)
            .currentHealthyReplicas(healthyCount)
            .currentDesiredReplicas(policy.getDesiredReplicas())
            .observedRequestRate(observedRps)
            .activeRequests(activeRequests)
            .avgLatencyMs(avgLatency)
            .errorRatePercent(errorRate)
            .metricsAvailable(metricsAvailable)
            .latestPrediction(prediction)
            .evaluationTime(Instant.now())
            .build();

        ScalingDecision decision = decisionEngine.evaluate(context);

        // 4. Handle non-scaling outcomes
        if (decision.decisionType() != ScalingDecisionType.SCALE_UP
            && decision.decisionType() != ScalingDecisionType.SCALE_DOWN) {
            log.debug("Scaling evaluation for websiteId={}: {} - {}", websiteId, decision.decisionType(), decision.reason());
            return new ScalingExecutionResult(
                websiteId, decision, ScalingOperationStatus.SUCCEEDED, healthyCount, healthyCount, decision.reason(), Instant.now()
            );
        }

        // 5. Execute Scale-Up
        if (decision.decisionType() == ScalingDecisionType.SCALE_UP) {
            return executeScaleUp(website, policy, healthyCount, decision);
        }

        // 6. Execute Scale-Down
        return executeScaleDown(website, policy, servers, healthyServers, decision);
    }

    private ScalingExecutionResult executeScaleUp(
        Website website,
        ScalingPolicy policy,
        int currentReplicas,
        ScalingDecision decision
    ) {
        Long tenantId = website.getTenant().getId();
        int delta = decision.proposedReplicas() - currentReplicas;
        if (delta <= 0) {
            return new ScalingExecutionResult(
                website.getId(), decision, ScalingOperationStatus.SUCCEEDED,
                currentReplicas, currentReplicas, "No additional replicas required", Instant.now()
            );
        }

        // Security check: tenant quota
        long currentTenantReplicas = backendServerRepository.countByWebsite_TenantAndEnabledTrue(website.getTenant());
        if (currentTenantReplicas + delta > properties.getScaling().getMaxReplicasPerTenant()) {
            String msg = "Scale-up blocked: Tenant replica limit (" + properties.getScaling().getMaxReplicasPerTenant() + ") exceeded";
            log.warn(msg);
            return new ScalingExecutionResult(
                website.getId(), decision, ScalingOperationStatus.FAILED, currentReplicas, currentReplicas, msg, Instant.now()
            );
        }

        // Security check: global system capacity
        long totalGlobalReplicas = backendServerRepository.count();
        if (totalGlobalReplicas + delta > properties.getScaling().getGlobalMaxReplicas()) {
            String msg = "Scale-up blocked: Global system replica capacity (" + properties.getScaling().getGlobalMaxReplicas() + ") exceeded";
            log.warn(msg);
            return new ScalingExecutionResult(
                website.getId(), decision, ScalingOperationStatus.FAILED, currentReplicas, currentReplicas, msg, Instant.now()
            );
        }

        ScalingEvent event = ScalingEvent.builder()
            .tenantId(tenantId)
            .websiteId(website.getId())
            .previousReplicas(currentReplicas)
            .targetReplicas(decision.proposedReplicas())
            .triggerType(decision.triggerType())
            .decisionReason(decision.reason())
            .status(ScalingOperationStatus.IN_PROGRESS)
            .build();
        event = scalingEventRepository.save(event);

        int addedCount = 0;
        try {
            for (int i = 0; i < delta; i++) {
                String instanceName = "auto-" + website.getId() + "-" + System.currentTimeMillis() % 100000;
                ContainerInstance instance = containerAdapter.createAndStartInstance(website.getId(), instanceName, 0);

                // Verify health check before registering for routing
                boolean healthy = containerAdapter.isContainerHealthy(website.getId(), instance.containerId());
                if (!healthy) {
                    containerAdapter.stopAndRemoveInstance(website.getId(), instance.containerId());
                    throw new RuntimeException("Health verification failed for container " + instance.containerId());
                }

                BackendServer newServer = BackendServer.builder()
                    .website(website)
                    .name(instance.name())
                    .host(instance.host())
                    .port(instance.port())
                    .weight(1)
                    .enabled(true)
                    .healthStatus(HealthStatus.HEALTHY)
                    .build();

                newServer = backendServerRepository.save(newServer);
                backendStateTracker.getOrCreate(newServer);
                addedCount++;
            }

            int finalCount = currentReplicas + addedCount;
            policy.setDesiredReplicas(finalCount);
            policy.setLastScaleUpAt(Instant.now());
            scalingPolicyRepository.save(policy);

            event.setStatus(ScalingOperationStatus.SUCCEEDED);
            event.setFinalReplicas(finalCount);
            event.setCompletedAt(Instant.now());
            scalingEventRepository.save(event);

            log.info("Safe scale-up succeeded for websiteId={}: added {} replicas, new total={}", website.getId(), addedCount, finalCount);
            return new ScalingExecutionResult(
                website.getId(), decision, ScalingOperationStatus.SUCCEEDED, currentReplicas, finalCount, "Scaled up successfully", Instant.now()
            );

        } catch (Exception e) {
            log.error("Safe scale-up failed for websiteId={}: {}", website.getId(), e.getMessage());
            int finalCount = currentReplicas + addedCount;
            event.setStatus(ScalingOperationStatus.FAILED);
            event.setFailureReason("Scale-up interrupted: " + e.getMessage());
            event.setFinalReplicas(finalCount);
            event.setCompletedAt(Instant.now());
            scalingEventRepository.save(event);

            return new ScalingExecutionResult(
                website.getId(), decision, ScalingOperationStatus.FAILED, currentReplicas, finalCount, e.getMessage(), Instant.now()
            );
        }
    }

    private ScalingExecutionResult executeScaleDown(
        Website website,
        ScalingPolicy policy,
        List<BackendServer> allServers,
        List<BackendServer> healthyServers,
        ScalingDecision decision
    ) {
        int currentCount = healthyServers.size();
        int delta = currentCount - decision.proposedReplicas();

        // Safety Rule: Never terminate the final healthy backend instance
        if (currentCount <= 1 || currentCount - delta < policy.getMinReplicas()) {
            String msg = "Scale-down safely blocked: cannot reduce healthy count below minimum (" + policy.getMinReplicas() + ")";
            log.warn(msg);
            return new ScalingExecutionResult(
                website.getId(), decision, ScalingOperationStatus.CANCELLED, currentCount, currentCount, msg, Instant.now()
            );
        }

        ScalingEvent event = ScalingEvent.builder()
            .tenantId(website.getTenant().getId())
            .websiteId(website.getId())
            .previousReplicas(currentCount)
            .targetReplicas(decision.proposedReplicas())
            .triggerType(decision.triggerType())
            .decisionReason(decision.reason())
            .status(ScalingOperationStatus.IN_PROGRESS)
            .build();
        event = scalingEventRepository.save(event);

        int removedCount = 0;
        try {
            // Select candidate instances for removal with lowest active requests
            List<BackendServer> candidates = new ArrayList<>(healthyServers);
            candidates.sort(Comparator.comparingInt(s ->
                backendStateTracker.contains(s.getId()) ? backendStateTracker.getActiveRequests(s.getId()) : 0
            ));

            int drainTimeoutSeconds = properties.getScaling().getDrainTimeoutSeconds();

            for (int i = 0; i < delta && !candidates.isEmpty(); i++) {
                // Safety guard: ensure we do not terminate the last healthy server in the list
                if (candidates.size() <= 1) {
                    break;
                }

                BackendServer candidate = candidates.remove(0);

                // Step 1: Administratively disable candidate so proxy stops routing new traffic to it
                candidate.setEnabled(false);
                candidate = backendServerRepository.save(candidate);

                // Step 2: Graceful Draining: wait for in-flight requests to reach zero within bounded timeout
                boolean drained = waitForDraining(candidate.getId(), drainTimeoutSeconds);
                if (!drained) {
                    log.warn("Drain timeout ({}s) reached for backendId={}. Re-enabling instance to protect service availability",
                        drainTimeoutSeconds, candidate.getId());
                    candidate.setEnabled(true);
                    backendServerRepository.save(candidate);

                    event.setStatus(ScalingOperationStatus.CANCELLED);
                    event.setFailureReason("Drain timeout exceeded for backend " + candidate.getId() + "; aborted to preserve in-flight requests");
                    event.setFinalReplicas(currentCount - removedCount);
                    event.setCompletedAt(Instant.now());
                    scalingEventRepository.save(event);

                    return new ScalingExecutionResult(
                        website.getId(), decision, ScalingOperationStatus.CANCELLED,
                        currentCount, currentCount - removedCount, "Scale-down aborted due to active request drain timeout", Instant.now()
                    );
                }

                // Step 3: Remove container and clean up registration
                containerAdapter.stopAndRemoveInstance(website.getId(), "sim-" + website.getId() + "-" + candidate.getPort());
                backendServerRepository.delete(candidate);
                removedCount++;
            }

            int finalCount = currentCount - removedCount;
            policy.setDesiredReplicas(finalCount);
            policy.setLastScaleDownAt(Instant.now());
            scalingPolicyRepository.save(policy);

            event.setStatus(ScalingOperationStatus.SUCCEEDED);
            event.setFinalReplicas(finalCount);
            event.setCompletedAt(Instant.now());
            scalingEventRepository.save(event);

            log.info("Safe scale-down succeeded for websiteId={}: removed {} replicas, new total={}", website.getId(), removedCount, finalCount);
            return new ScalingExecutionResult(
                website.getId(), decision, ScalingOperationStatus.SUCCEEDED, currentCount, finalCount, "Scaled down successfully", Instant.now()
            );

        } catch (Exception e) {
            log.error("Safe scale-down failed for websiteId={}: {}", website.getId(), e.getMessage());
            int finalCount = currentCount - removedCount;
            event.setStatus(ScalingOperationStatus.FAILED);
            event.setFailureReason("Scale-down error: " + e.getMessage());
            event.setFinalReplicas(finalCount);
            event.setCompletedAt(Instant.now());
            scalingEventRepository.save(event);

            return new ScalingExecutionResult(
                website.getId(), decision, ScalingOperationStatus.FAILED, currentCount, finalCount, e.getMessage(), Instant.now()
            );
        }
    }

    private boolean waitForDraining(Long serverId, int timeoutSeconds) {
        long deadline = System.currentTimeMillis() + (timeoutSeconds * 1000L);
        while (System.currentTimeMillis() < deadline) {
            if (!backendStateTracker.contains(serverId) || backendStateTracker.getActiveRequests(serverId) <= 0) {
                return true;
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return !backendStateTracker.contains(serverId) || backendStateTracker.getActiveRequests(serverId) <= 0;
    }
}
