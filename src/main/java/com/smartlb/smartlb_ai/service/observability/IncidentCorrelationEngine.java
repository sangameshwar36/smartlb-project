package com.smartlb.smartlb_ai.service.observability;

import com.smartlb.smartlb_ai.entity.AlertRecord;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.AlertStatus;
import com.smartlb.smartlb_ai.enums.CircuitBreakerState;
import com.smartlb.smartlb_ai.repository.AlertRecordRepository;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.state.BackendRuntimeState;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Intelligent Incident Correlation Engine.
 * Correlates disparate operational signals (telemetry, active alerts, circuit breakers, health checks)
 * to formulate evidence-based root cause hypotheses without hallucinating causes.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class IncidentCorrelationEngine {

    private final AlertRecordRepository alertRecordRepository;
    private final BackendStateTracker backendStateTracker;
    private final WebsiteRepository websiteRepository;
    private final BackendServerRepository backendServerRepository;

    /**
     * Produces correlated incident reports for active operational signals.
     */
    public List<CorrelatedIncident> correlateActiveSignals(Long tenantId) {
        List<AlertRecord> openAlerts = (tenantId != null)
            ? alertRecordRepository.findByTenantIdAndStatusIn(tenantId, List.of(AlertStatus.OPEN, AlertStatus.ACKNOWLEDGED))
            : alertRecordRepository.findByStatusIn(List.of(AlertStatus.OPEN, AlertStatus.ACKNOWLEDGED));

        // Group alerts by websiteId (or tenantId if websiteId is null)
        Map<Long, List<AlertRecord>> alertsByWebsite = openAlerts.stream()
            .collect(Collectors.groupingBy(a -> a.getWebsiteId() != null ? a.getWebsiteId() : 0L));

        List<CorrelatedIncident> correlatedIncidents = new ArrayList<>();

        for (Map.Entry<Long, List<AlertRecord>> entry : alertsByWebsite.entrySet()) {
            Long websiteId = entry.getKey();
            List<AlertRecord> alerts = entry.getValue();

            Optional<Website> websiteOpt = (websiteId > 0) ? websiteRepository.findById(websiteId) : Optional.empty();
            String domain = websiteOpt.map(Website::getDomain).orElse("System / Multi-Tenant");
            Long effectiveTenantId = websiteOpt.map(w -> w.getTenant().getId()).orElse(tenantId != null ? tenantId : 1L);

            correlatedIncidents.add(buildCorrelatedIncident(effectiveTenantId, websiteId, domain, alerts));
        }

        // Also check if any backends have circuit breakers OPEN even if alerts were acknowledged
        if (correlatedIncidents.isEmpty() && tenantId != null) {
            checkOpenCircuitBreakers(tenantId, correlatedIncidents);
        }

        return correlatedIncidents;
    }

    private CorrelatedIncident buildCorrelatedIncident(
        Long tenantId,
        Long websiteId,
        String domain,
        List<AlertRecord> alerts
    ) {
        String correlationId = "CORR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Instant firstSeen = alerts.stream()
            .map(AlertRecord::getCreatedAt)
            .filter(Objects::nonNull)
            .min(Instant::compareTo)
            .orElse(Instant.now());

        Instant lastSeen = alerts.stream()
            .map(AlertRecord::getCreatedAt)
            .filter(Objects::nonNull)
            .max(Instant::compareTo)
            .orElse(Instant.now());

        List<String> contributingFactors = new ArrayList<>();
        List<String> affectedComponents = new ArrayList<>();
        List<String> recommendedActions = new ArrayList<>();

        boolean has504OrTimeout = false;
        boolean has502OrConnect = false;
        boolean hasCircuitBreaker = false;
        boolean hasSlaBreach = false;

        for (AlertRecord alert : alerts) {
            contributingFactors.add(String.format("[%s] %s: %s", alert.getSeverity(), alert.getTitle(), alert.getMessage()));
            if (alert.getMessage() != null) {
                String msgLower = alert.getMessage().toLowerCase();
                if (msgLower.contains("timeout") || msgLower.contains("504") || msgLower.contains("latency")) {
                    has504OrTimeout = true;
                }
                if (msgLower.contains("connect") || msgLower.contains("502") || msgLower.contains("unhealthy")) {
                    has502OrConnect = true;
                }
                if (msgLower.contains("circuit breaker")) {
                    hasCircuitBreaker = true;
                }
                if (msgLower.contains("slo") || msgLower.contains("sla")) {
                    hasSlaBreach = true;
                }
            }
        }

        // Check backend server circuit breaker states
        if (websiteId > 0) {
            List<BackendServer> backends = backendServerRepository.findByWebsiteId(websiteId);
            for (BackendServer server : backends) {
                BackendRuntimeState state = backendStateTracker.getOrCreate(server);
                if (state.getCircuitBreakerState() == CircuitBreakerState.OPEN) {
                    hasCircuitBreaker = true;
                    affectedComponents.add("BackendServer: " + server.getName() + " (" + server.getHost() + ":" + server.getPort() + ") [CIRCUIT_BREAKER_OPEN]");
                } else if (state.getHealthStatus() != com.smartlb.smartlb_ai.enums.HealthStatus.HEALTHY) {
                    affectedComponents.add("BackendServer: " + server.getName() + " [UNHEALTHY]");
                }
            }
        }

        if (affectedComponents.isEmpty()) {
            affectedComponents.add("Website: " + domain);
        }

        // Determine explainable hypothesis
        String rootCauseHypothesis;
        String severity;
        String title;

        if (hasCircuitBreaker && has502OrConnect) {
            severity = "CRITICAL";
            title = "Backend Service Outage & Circuit Breaker Isolation";
            rootCauseHypothesis = "One or more backend instances crashed or refused connections. Circuit breaker opened to protect healthy nodes.";
            recommendedActions.add("Inspect target process uptime and stdout/stderr container logs.");
            recommendedActions.add("Verify network reachability and host port accessibility.");
            recommendedActions.add("Wait for circuit breaker open window cooldown before triggering canary health checks.");
        } else if (has504OrTimeout) {
            severity = "HIGH";
            title = "Upstream Saturation & Latency Degradation";
            rootCauseHypothesis = "Upstream backend nodes are saturated, experiencing GC pauses, or slow database queries causing gateway response timeouts.";
            recommendedActions.add("Check backend JVM heap utilization, thread pool exhaustion, and CPU usage.");
            recommendedActions.add("Trigger auto-scaling or register additional backend instances to distribute traffic load.");
            recommendedActions.add("Inspect slow database queries and connection pool contention.");
        } else if (hasSlaBreach) {
            severity = "HIGH";
            title = "SLO Error Budget Exhaustion Alert";
            rootCauseHypothesis = "Sustained error rate or latency breaches are rapidly burning tenant error budget faster than recovery rate.";
            recommendedActions.add("Initiate SRE incident investigation bridge.");
            recommendedActions.add("Consider traffic failover or graceful degradation.");
        } else {
            severity = "MEDIUM";
            title = "Operational Anomaly Detected on " + domain;
            rootCauseHypothesis = "Correlated operational warning signals observed across request routing telemetry.";
            recommendedActions.add("Review real-time metrics and structured logs around the incident timestamp.");
        }

        return CorrelatedIncident.builder()
            .correlationId(correlationId)
            .tenantId(tenantId)
            .websiteId(websiteId)
            .websiteDomain(domain)
            .severity(severity)
            .title(title)
            .rootCauseHypothesis(rootCauseHypothesis)
            .contributingFactors(contributingFactors)
            .affectedComponents(affectedComponents)
            .recommendedActions(recommendedActions)
            .firstObserved(firstSeen)
            .lastObserved(lastSeen)
            .correlatedAlertCount(alerts.size())
            .state("ACTIVE")
            .build();
    }

    private void checkOpenCircuitBreakers(Long tenantId, List<CorrelatedIncident> list) {
        List<Website> websites = websiteRepository.findByTenantId(tenantId);
        for (Website website : websites) {
            List<BackendServer> backends = backendServerRepository.findByWebsite(website);
            for (BackendServer b : backends) {
                BackendRuntimeState state = backendStateTracker.getOrCreate(b);
                if (state.getCircuitBreakerState() == CircuitBreakerState.OPEN) {
                    list.add(CorrelatedIncident.builder()
                        .correlationId("CORR-CB-" + b.getId())
                        .tenantId(tenantId)
                        .websiteId(website.getId())
                        .websiteDomain(website.getDomain())
                        .severity("HIGH")
                        .title("Circuit Breaker OPEN: " + b.getName())
                        .rootCauseHypothesis("Backend instance exceeded failure threshold and is isolated by circuit breaker.")
                        .contributingFactors(List.of("Consecutive failures: " + state.getConsecutiveFailures()))
                        .affectedComponents(List.of(b.getName() + " (" + b.getHost() + ":" + b.getPort() + ")"))
                        .recommendedActions(List.of("Investigate backend container/process health."))
                        .firstObserved(Instant.now())
                        .lastObserved(Instant.now())
                        .correlatedAlertCount(1)
                        .state("ACTIVE")
                        .build());
                }
            }
        }
    }
}
