package com.smartlb.smartlb_ai.service.anomaly;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.anomaly.*;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Incident;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.AnomalySeverity;
import com.smartlb.smartlb_ai.enums.IncidentStatus;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.AnomalyRecordRepository;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.IncidentRepository;
import com.smartlb.smartlb_ai.repository.RecoveryExecutionRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.healing.IncidentResponseService;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Service managing tenant-isolated queries and operations for anomalies,
 * incidents, circuit breakers, and self-healing histories.
 */
@Service
public class AnomalyManagementService {

    private final SmartLbProperties properties;
    private final TenantAccessValidator accessValidator;
    private final AnomalyRecordRepository anomalyRecordRepository;
    private final IncidentRepository incidentRepository;
    private final RecoveryExecutionRepository recoveryExecutionRepository;
    private final BackendServerRepository backendServerRepository;
    private final BackendStateTracker backendStateTracker;
    private final IncidentResponseService incidentResponseService;
    private final AnomalyDetectionService anomalyDetectionService;

    public AnomalyManagementService(
        SmartLbProperties properties,
        TenantAccessValidator accessValidator,
        AnomalyRecordRepository anomalyRecordRepository,
        IncidentRepository incidentRepository,
        RecoveryExecutionRepository recoveryExecutionRepository,
        BackendServerRepository backendServerRepository,
        BackendStateTracker backendStateTracker,
        IncidentResponseService incidentResponseService,
        AnomalyDetectionService anomalyDetectionService
    ) {
        this.properties = properties;
        this.accessValidator = accessValidator;
        this.anomalyRecordRepository = anomalyRecordRepository;
        this.incidentRepository = incidentRepository;
        this.recoveryExecutionRepository = recoveryExecutionRepository;
        this.backendServerRepository = backendServerRepository;
        this.backendStateTracker = backendStateTracker;
        this.incidentResponseService = incidentResponseService;
        this.anomalyDetectionService = anomalyDetectionService;
    }

    @Transactional(readOnly = true)
    public PageResponse<AnomalyRecordResponse> getAnomalies(Long tenantId, Long websiteId, Pageable pageable) {
        accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        var page = anomalyRecordRepository.findByWebsiteIdOrderByDetectedAtDesc(websiteId, pageable);
        return PageResponse.of(page.map(AnomalyRecordResponse::fromEntity));
    }

    @Transactional(readOnly = true)
    public AnomalyRecordResponse getAnomaly(Long tenantId, Long websiteId, Long anomalyId) {
        accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        var anomaly = anomalyRecordRepository.findById(anomalyId)
            .orElseThrow(() -> new ResourceNotFoundException("Anomaly not found: " + anomalyId));
        if (!anomaly.getWebsiteId().equals(websiteId) || !anomaly.getTenantId().equals(tenantId)) {
            throw new ResourceNotFoundException("Anomaly not found for website: " + anomalyId);
        }
        return AnomalyRecordResponse.fromEntity(anomaly);
    }

    @Transactional(readOnly = true)
    public PageResponse<IncidentResponse> getIncidents(Long tenantId, Long websiteId, Pageable pageable) {
        accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        var page = incidentRepository.findByWebsiteIdOrderByCreatedAtDesc(websiteId, pageable);
        return PageResponse.of(page.map(IncidentResponse::fromEntity));
    }

    @Transactional(readOnly = true)
    public IncidentResponse getIncident(Long tenantId, Long websiteId, Long incidentId) {
        accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        var inc = incidentRepository.findById(incidentId)
            .orElseThrow(() -> new ResourceNotFoundException("Incident not found: " + incidentId));
        if (!inc.getWebsiteId().equals(websiteId) || !inc.getTenantId().equals(tenantId)) {
            throw new ResourceNotFoundException("Incident not found for website: " + incidentId);
        }
        return IncidentResponse.fromEntity(inc);
    }

    public IncidentResponse acknowledgeIncident(Long tenantId, Long websiteId, Long incidentId, String actor) {
        accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        Incident inc = incidentResponseService.acknowledgeIncident(tenantId, incidentId, actor);
        return IncidentResponse.fromEntity(inc);
    }

    public IncidentResponse resolveIncident(Long tenantId, Long websiteId, Long incidentId, String actor, String notes) {
        accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        Incident inc = incidentResponseService.resolveIncident(tenantId, incidentId, actor, notes);
        return IncidentResponse.fromEntity(inc);
    }

    @Transactional(readOnly = true)
    public List<CircuitBreakerStatusResponse> getCircuitBreakers(Long tenantId, Long websiteId) {
        Website website = accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        List<BackendServer> servers = backendServerRepository.findByWebsite(website);

        List<CircuitBreakerStatusResponse> list = new ArrayList<>();
        for (BackendServer s : servers) {
            int active = backendStateTracker.contains(s.getId()) ? backendStateTracker.getActiveRequests(s.getId()) : 0;
            list.add(new CircuitBreakerStatusResponse(
                s.getId(),
                s.getName(),
                s.getHost(),
                s.getPort(),
                backendStateTracker.getCircuitBreakerState(s),
                active
            ));
        }
        return list;
    }

    public void resetCircuitBreaker(Long tenantId, Long websiteId, Long backendId) {
        accessValidator.verifyAndGetServer(tenantId, websiteId, backendId);
        backendStateTracker.resetCircuitBreaker(backendId);
    }

    @Transactional(readOnly = true)
    public PageResponse<RecoveryExecutionResponse> getRecoveryHistory(Long tenantId, Long websiteId, Pageable pageable) {
        accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        var page = recoveryExecutionRepository.findByWebsiteIdOrderByStartedAtDesc(websiteId, pageable);
        return PageResponse.of(page.map(RecoveryExecutionResponse::fromEntity));
    }

    @Transactional(readOnly = true)
    public AnomalyOverviewResponse getOverview(Long tenantId, Long websiteId) {
        accessValidator.verifyAndGetWebsite(tenantId, websiteId);

        long total = anomalyRecordRepository.findByWebsiteIdOrderByDetectedAtDesc(websiteId, Pageable.unpaged()).getTotalElements();
        long crit = anomalyRecordRepository.countByWebsiteIdAndSeverity(websiteId, AnomalySeverity.CRITICAL);
        long high = anomalyRecordRepository.countByWebsiteIdAndSeverity(websiteId, AnomalySeverity.HIGH);
        long med = anomalyRecordRepository.countByWebsiteIdAndSeverity(websiteId, AnomalySeverity.MEDIUM);
        long low = anomalyRecordRepository.countByWebsiteIdAndSeverity(websiteId, AnomalySeverity.LOW);
        long open = incidentRepository.countByWebsiteIdAndStatus(websiteId, IncidentStatus.OPEN)
            + incidentRepository.countByWebsiteIdAndStatus(websiteId, IncidentStatus.MITIGATING);

        return new AnomalyOverviewResponse(
            total, crit, high, med, low, open, "isolation-forest-1.0.0", properties.getMl().isEnabled()
        );
    }

    public List<AnomalyRecordResponse> triggerEvaluation(Long tenantId, Long websiteId) {
        accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        var anomalies = anomalyDetectionService.evaluateWebsite(websiteId);
        return anomalies.stream().map(AnomalyRecordResponse::fromEntity).toList();
    }
}
