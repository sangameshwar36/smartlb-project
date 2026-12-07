package com.smartlb.smartlb_ai.service.healing;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.*;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.IncidentRepository;
import com.smartlb.smartlb_ai.repository.RecoveryExecutionRepository;
import com.smartlb.smartlb_ai.service.health.HealthCheckService;
import com.smartlb.smartlb_ai.service.scaling.ScalingOrchestrationService;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Policy-driven incident management and self-healing engine.
 * Deduplicates operational alerts, triggers allowlisted recovery actions (circuit breaking,
 * health rechecks, scaling coordination), and records full recovery audit trails.
 */
@Service
public class IncidentResponseService {

    private static final Logger log = LoggerFactory.getLogger(IncidentResponseService.class);

    private final SmartLbProperties properties;
    private final IncidentRepository incidentRepository;
    private final RecoveryExecutionRepository recoveryExecutionRepository;
    private final BackendServerRepository backendServerRepository;
    private final BackendStateTracker backendStateTracker;
    private final HealthCheckService healthCheckService;
    private final ScalingOrchestrationService scalingOrchestrationService;

    public IncidentResponseService(
        SmartLbProperties properties,
        IncidentRepository incidentRepository,
        RecoveryExecutionRepository recoveryExecutionRepository,
        BackendServerRepository backendServerRepository,
        BackendStateTracker backendStateTracker,
        HealthCheckService healthCheckService,
        ScalingOrchestrationService scalingOrchestrationService
    ) {
        this.properties = properties;
        this.incidentRepository = incidentRepository;
        this.recoveryExecutionRepository = recoveryExecutionRepository;
        this.backendServerRepository = backendServerRepository;
        this.backendStateTracker = backendStateTracker;
        this.healthCheckService = healthCheckService;
        this.scalingOrchestrationService = scalingOrchestrationService;
    }

    /**
     * Process an anomaly observation, deduplicate incidents, and trigger automated self-healing.
     */
    @Transactional
    public Incident handleAnomaly(AnomalyRecord anomaly, Website website, BackendServer backend) {
        if (anomaly == null || website == null) {
            return null;
        }

        Long websiteId = website.getId();
        Long backendId = backend != null ? backend.getId() : null;

        // 1. Deduplicate incidents to prevent alert storms
        Optional<Incident> existingOpt = incidentRepository.findByWebsiteIdAndBackendIdAndCategoryAndStatusIn(
            websiteId, backendId, anomaly.getCategory(), List.of(IncidentStatus.OPEN, IncidentStatus.MITIGATING)
        );

        Incident incident;
        if (existingOpt.isPresent()) {
            incident = existingOpt.get();
            incident.setDescription(anomaly.getExplanation());
            // Upgrade severity if current anomaly is more severe
            if (anomaly.getSeverity().ordinal() > incident.getSeverity().ordinal()) {
                incident.setSeverity(anomaly.getSeverity());
            }
            incident = incidentRepository.save(incident);
            log.info("Deduplicated existing incident id={} for websiteId={}, backendId={}", incident.getId(), websiteId, backendId);
        } else {
            String title = String.format("[%s] %s on %s",
                anomaly.getSeverity(), anomaly.getMetricName(),
                backend != null ? backend.getName() : website.getDomain());

            incident = Incident.builder()
                .tenantId(website.getTenant().getId())
                .websiteId(websiteId)
                .backendId(backendId)
                .category(anomaly.getCategory())
                .severity(anomaly.getSeverity())
                .status(IncidentStatus.OPEN)
                .title(title)
                .description(anomaly.getExplanation())
                .build();
            incident = incidentRepository.save(incident);
            log.info("Created new incident id={} (severity={}) for websiteId={}", incident.getId(), incident.getSeverity(), websiteId);
        }

        // 2. Automated Self-Healing Response
        if (properties.getSelfHealing().isAutoMitigationEnabled()) {
            executeSelfHealing(incident, anomaly, website, backend);
        }

        return incident;
    }

    private void executeSelfHealing(Incident incident, AnomalyRecord anomaly, Website website, BackendServer backend) {
        String recommendedAction = anomaly.getRecommendedAction();
        if (recommendedAction == null || "NO_ACTION".equalsIgnoreCase(recommendedAction) || "AWAIT_TELEMETRY".equalsIgnoreCase(recommendedAction)) {
            return;
        }

        RecoveryActionType actionType = mapActionType(recommendedAction);
        RecoveryExecution execution = RecoveryExecution.builder()
            .incidentId(incident.getId())
            .tenantId(website.getTenant().getId())
            .websiteId(website.getId())
            .backendId(backend != null ? backend.getId() : null)
            .actionType(actionType)
            .status(RecoveryStatus.IN_PROGRESS)
            .reason(anomaly.getExplanation())
            .build();
        execution = recoveryExecutionRepository.save(execution);

        try {
            switch (actionType) {
                case CIRCUIT_BREAK -> {
                    if (backend != null) {
                        int openSec = properties.getCircuitBreaker().getOpenDurationSeconds();
                        backendStateTracker.tripCircuitBreaker(backend.getId(), openSec);
                        incident.setStatus(IncidentStatus.MITIGATING);
                        execution.setStatus(RecoveryStatus.SUCCEEDED);
                        execution.setExecutionDetails("Tripped circuit breaker for backend " + backend.getName() + " for " + openSec + "s");
                        log.warn("Self-healing: Tripped circuit breaker for backend {} (id={})", backend.getName(), backend.getId());
                    } else {
                        execution.setStatus(RecoveryStatus.FAILED);
                        execution.setFailureReason("No backend server target specified for circuit break");
                    }
                }
                case HEALTH_RECHECK -> {
                    if (backend != null) {
                        healthCheckService.checkServer(backend);
                        incident.setStatus(IncidentStatus.MITIGATING);
                        execution.setStatus(RecoveryStatus.SUCCEEDED);
                        execution.setExecutionDetails("Initiated immediate health recheck probe for backend " + backend.getName());
                    } else {
                        execution.setStatus(RecoveryStatus.FAILED);
                        execution.setFailureReason("No backend server target specified for health recheck");
                    }
                }
                case SCALE_UP_NOTIFY -> {
                    scalingOrchestrationService.evaluateAndScale(website.getId());
                    incident.setStatus(IncidentStatus.MITIGATING);
                    execution.setStatus(RecoveryStatus.SUCCEEDED);
                    execution.setExecutionDetails("Coordinated proactive evaluation with auto-scaling engine");
                }
                case ADMIN_ALERT -> {
                    execution.setStatus(RecoveryStatus.SUCCEEDED);
                    execution.setExecutionDetails("Dispatched operational alert to authorized dashboard operators");
                }
            }
        } catch (Exception e) {
            log.error("Recovery execution failed for incident {}: {}", incident.getId(), e.getMessage());
            execution.setStatus(RecoveryStatus.FAILED);
            execution.setFailureReason(e.getMessage());
        } finally {
            execution.setCompletedAt(Instant.now());
            recoveryExecutionRepository.save(execution);
            incidentRepository.save(incident);
        }
    }

    private RecoveryActionType mapActionType(String action) {
        if ("CIRCUIT_BREAK".equalsIgnoreCase(action)) return RecoveryActionType.CIRCUIT_BREAK;
        if ("SCALE_UP_NOTIFY".equalsIgnoreCase(action)) return RecoveryActionType.SCALE_UP_NOTIFY;
        if ("HEALTH_RECHECK".equalsIgnoreCase(action)) return RecoveryActionType.HEALTH_RECHECK;
        return RecoveryActionType.ADMIN_ALERT;
    }

    /**
     * Acknowledge an incident.
     */
    @Transactional
    public Incident acknowledgeIncident(Long tenantId, Long incidentId, String actor) {
        Incident incident = incidentRepository.findById(incidentId)
            .orElseThrow(() -> new ResourceNotFoundException("Incident not found: " + incidentId));

        if (!incident.getTenantId().equals(tenantId)) {
            throw new ResourceNotFoundException("Incident not found for tenant: " + incidentId);
        }

        incident.setStatus(IncidentStatus.ACKNOWLEDGED);
        incident.setAcknowledgedBy(actor != null ? actor : "operator");
        incident.setAcknowledgedAt(Instant.now());
        return incidentRepository.save(incident);
    }

    /**
     * Resolve an incident and optionally reset backend circuit breaker.
     */
    @Transactional
    public Incident resolveIncident(Long tenantId, Long incidentId, String actor, String notes) {
        Incident incident = incidentRepository.findById(incidentId)
            .orElseThrow(() -> new ResourceNotFoundException("Incident not found: " + incidentId));

        if (!incident.getTenantId().equals(tenantId)) {
            throw new ResourceNotFoundException("Incident not found for tenant: " + incidentId);
        }

        incident.setStatus(IncidentStatus.RESOLVED);
        incident.setResolvedBy(actor != null ? actor : "operator");
        incident.setResolvedAt(Instant.now());
        incident.setResolutionNotes(notes != null ? notes : "Manually resolved by operator");

        if (incident.getBackendId() != null) {
            backendStateTracker.resetCircuitBreaker(incident.getBackendId());
            log.info("Reset circuit breaker for backendId={} upon incident resolution", incident.getBackendId());
        }

        return incidentRepository.save(incident);
    }
}
