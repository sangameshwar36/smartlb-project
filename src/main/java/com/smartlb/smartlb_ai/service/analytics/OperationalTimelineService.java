package com.smartlb.smartlb_ai.service.analytics;

import com.smartlb.smartlb_ai.dto.analytics.OperationalEventResponse;
import com.smartlb.smartlb_ai.dto.analytics.OperationalTimelineResponse;
import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.repository.*;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class OperationalTimelineService {

    private final TenantAccessValidator tenantAccessValidator;
    private final WebsiteRepository websiteRepository;
    private final BackendServerRepository backendServerRepository;
    private final AnomalyRecordRepository anomalyRecordRepository;
    private final IncidentRepository incidentRepository;
    private final HealthTransitionEventRepository healthTransitionEventRepository;
    private final ScalingEventRepository scalingEventRepository;
    private final RecoveryExecutionRepository recoveryExecutionRepository;
    private final SlaViolationRepository slaViolationRepository;

    /**
     * Correlates and builds a unified operational timeline across all system subsystems.
     */
    @Transactional(readOnly = true)
    public OperationalTimelineResponse getTimeline(Long tenantId, Long websiteId, Integer minutesBack, Instant start, Instant end) {
        Tenant tenant = tenantAccessValidator.verifyAndGetTenant(tenantId);
        if (websiteId != null) {
            tenantAccessValidator.verifyAndGetWebsite(tenantId, websiteId);
        }

        Instant windowEnd = end != null ? end : Instant.now();
        Instant windowStart;
        if (start != null) {
            windowStart = start;
        } else {
            int minutes = (minutesBack != null && minutesBack > 0) ? minutesBack : 1440; // default 24 hours
            windowStart = windowEnd.minus(Duration.ofMinutes(minutes));
        }

        // Cache website & backend names for enrichment
        Map<Long, String> websiteDomains = new HashMap<>();
        for (Website w : websiteRepository.findByTenant(tenant)) {
            websiteDomains.put(w.getId(), w.getDomain());
        }

        Map<Long, String> backendNames = new HashMap<>();
        for (BackendServer s : backendServerRepository.findByWebsite_Tenant(tenant)) {
            backendNames.put(s.getId(), s.getName());
        }

        List<OperationalEventResponse> events = new ArrayList<>();

        // 1. Anomaly Records
        List<AnomalyRecord> anomalies = anomalyRecordRepository.findByTenantIdAndDetectedAtAfter(tenantId, windowStart);
        for (AnomalyRecord a : anomalies) {
            if (websiteId != null && !websiteId.equals(a.getWebsiteId())) continue;
            if (a.getDetectedAt().isAfter(windowEnd)) continue;

            events.add(OperationalEventResponse.builder()
                .id("anomaly-" + a.getId())
                .sourceId(a.getId())
                .eventType("ANOMALY")
                .tenantId(tenantId)
                .websiteId(a.getWebsiteId())
                .websiteDomain(websiteDomains.get(a.getWebsiteId()))
                .backendId(a.getBackendId())
                .backendName(a.getBackendId() != null ? backendNames.get(a.getBackendId()) : null)
                .severity(a.getSeverity() != null ? a.getSeverity().name() : "WARNING")
                .title("Anomaly Detected: " + a.getMetricName())
                .description(String.format("Observed value %.2f deviated %.1f%% from baseline %.2f",
                    a.getObservedValue(), a.getDeviationPercent(), a.getBaselineValue()))
                .timestamp(a.getDetectedAt())
                .build());
        }

        // 2. Operational Incidents
        List<Incident> incidents = incidentRepository.findByTenantIdAndCreatedAtAfter(tenantId, windowStart);
        for (Incident inc : incidents) {
            if (websiteId != null && !websiteId.equals(inc.getWebsiteId())) continue;
            if (inc.getCreatedAt().isAfter(windowEnd)) continue;

            events.add(OperationalEventResponse.builder()
                .id("incident-" + inc.getId())
                .sourceId(inc.getId())
                .eventType("INCIDENT")
                .tenantId(tenantId)
                .websiteId(inc.getWebsiteId())
                .websiteDomain(websiteDomains.get(inc.getWebsiteId()))
                .backendId(inc.getBackendId())
                .backendName(inc.getBackendId() != null ? backendNames.get(inc.getBackendId()) : null)
                .severity(inc.getSeverity() != null ? inc.getSeverity().name() : "CRITICAL")
                .title("Incident: " + inc.getTitle())
                .description(inc.getDescription())
                .timestamp(inc.getCreatedAt())
                .build());
        }

        // 3. Health & Circuit Breaker Transitions
        List<HealthTransitionEvent> healthEvents = healthTransitionEventRepository.findByTenantIdOrderByTimestampDesc(
            tenantId, PageRequest.of(0, 500)
        );

        for (HealthTransitionEvent h : healthEvents) {
            if (websiteId != null && !websiteId.equals(h.getWebsiteId())) continue;
            if (h.getTimestamp().isBefore(windowStart) || h.getTimestamp().isAfter(windowEnd)) continue;

            String sev = h.getNewStatus() == com.smartlb.smartlb_ai.enums.HealthStatus.UNHEALTHY ? "WARNING" : "INFO";
            events.add(OperationalEventResponse.builder()
                .id("health-" + h.getId())
                .sourceId(h.getId())
                .eventType("HEALTH_TRANSITION")
                .tenantId(tenantId)
                .websiteId(h.getWebsiteId())
                .websiteDomain(websiteDomains.get(h.getWebsiteId()))
                .backendId(h.getBackendId())
                .backendName(h.getBackendName())
                .severity(sev)
                .title(String.format("Backend %s health transition: %s -> %s",
                    h.getBackendName(), h.getPreviousStatus(), h.getNewStatus()))
                .description(h.getReason() != null ? h.getReason() : "State transition triggered by health monitor")
                .timestamp(h.getTimestamp())
                .build());
        }

        // 4. Auto-Scaling Operations
        List<ScalingEvent> scalingList = scalingEventRepository.findByTenantIdOrderByCreatedAtDesc(
            tenantId, PageRequest.of(0, 200)
        ).getContent();

        for (ScalingEvent sc : scalingList) {
            if (websiteId != null && !websiteId.equals(sc.getWebsiteId())) continue;
            if (sc.getCreatedAt().isBefore(windowStart) || sc.getCreatedAt().isAfter(windowEnd)) continue;

            events.add(OperationalEventResponse.builder()
                .id("scaling-" + sc.getId())
                .sourceId(sc.getId())
                .eventType("SCALING")
                .tenantId(tenantId)
                .websiteId(sc.getWebsiteId())
                .websiteDomain(websiteDomains.get(sc.getWebsiteId()))
                .severity("INFO")
                .title(String.format("Auto-scaling: %d -> %d replicas (%s)",
                    sc.getPreviousReplicas(), sc.getTargetReplicas(), sc.getStatus()))
                .description(sc.getDecisionReason() != null ? sc.getDecisionReason() : "Triggered by: " + sc.getTriggerType())
                .timestamp(sc.getCreatedAt())
                .build());
        }

        // 5. Self-Healing Recoveries
        List<RecoveryExecution> recoveries = recoveryExecutionRepository.findByTenantIdOrderByStartedAtDesc(
            tenantId, PageRequest.of(0, 200)
        ).getContent();

        for (RecoveryExecution rec : recoveries) {
            if (websiteId != null && !websiteId.equals(rec.getWebsiteId())) continue;
            if (rec.getStartedAt().isBefore(windowStart) || rec.getStartedAt().isAfter(windowEnd)) continue;

            events.add(OperationalEventResponse.builder()
                .id("recovery-" + rec.getId())
                .sourceId(rec.getId())
                .eventType("RECOVERY")
                .tenantId(tenantId)
                .websiteId(rec.getWebsiteId())
                .websiteDomain(websiteDomains.get(rec.getWebsiteId()))
                .backendId(rec.getBackendId())
                .backendName(rec.getBackendId() != null ? backendNames.get(rec.getBackendId()) : null)
                .severity(rec.getStatus() == com.smartlb.smartlb_ai.enums.RecoveryStatus.SUCCEEDED ? "INFO" : "WARNING")
                .title("Self-Healing Action: " + rec.getActionType())
                .description(rec.getReason() != null ? rec.getReason() : "Self-healing mitigation executed")
                .timestamp(rec.getStartedAt())
                .build());
        }

        // 6. SLA Violations
        List<SlaViolation> violations = slaViolationRepository.findByTenantIdAndCreatedAtBetweenOrderByCreatedAtDesc(
            tenantId, windowStart, windowEnd
        );

        for (SlaViolation v : violations) {
            if (websiteId != null && !websiteId.equals(v.getWebsiteId())) continue;

            events.add(OperationalEventResponse.builder()
                .id("sla-violation-" + v.getId())
                .sourceId(v.getId())
                .eventType("SLA_VIOLATION")
                .tenantId(tenantId)
                .websiteId(v.getWebsiteId())
                .websiteDomain(websiteDomains.get(v.getWebsiteId()))
                .severity("CRITICAL")
                .title("SLA Objective Breach: " + v.getMetricName())
                .description(v.getEvidenceSummary())
                .timestamp(v.getCreatedAt())
                .build());
        }

        // Chronological sort: newest first
        events.sort(Comparator.comparing(OperationalEventResponse::getTimestamp).reversed());

        return OperationalTimelineResponse.builder()
            .tenantId(tenantId)
            .websiteId(websiteId)
            .totalEvents(events.size())
            .windowStart(windowStart)
            .windowEnd(windowEnd)
            .events(events)
            .build();
    }
}
