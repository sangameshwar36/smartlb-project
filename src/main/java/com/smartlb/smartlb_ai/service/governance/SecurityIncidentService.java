package com.smartlb.smartlb_ai.service.governance;

import com.smartlb.smartlb_ai.dto.governance.SecurityIncidentRequest;
import com.smartlb.smartlb_ai.dto.governance.SecurityIncidentResponse;
import com.smartlb.smartlb_ai.entity.SecurityIncident;
import com.smartlb.smartlb_ai.enums.SecurityIncidentStatus;
import com.smartlb.smartlb_ai.enums.SecuritySeverity;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.SecurityIncidentRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
public class SecurityIncidentService {

    private final SecurityIncidentRepository incidentRepository;

    @Autowired
    public SecurityIncidentService(SecurityIncidentRepository incidentRepository) {
        this.incidentRepository = incidentRepository;
    }

    @Transactional
    public SecurityIncident createIncident(SecurityIncidentRequest req) {
        String incidentNum = generateIncidentNumber();
        SecurityIncident incident = SecurityIncident.builder()
                .incidentNumber(incidentNum)
                .title(req.title())
                .description(req.description())
                .severity(req.severity() != null ? req.severity() : SecuritySeverity.MEDIUM)
                .status(SecurityIncidentStatus.OPEN)
                .tenantId(req.tenantId())
                .affectedResource(req.affectedResource())
                .assignedInvestigator(req.assignedInvestigator())
                .actionsTaken(req.actionsTaken())
                .build();

        SecurityIncident saved = incidentRepository.save(incident);
        log.warn("[SECURITY INCIDENT CREATED] number={} title={} severity={}",
                saved.getIncidentNumber(), saved.getTitle(), saved.getSeverity());
        return saved;
    }

    @Transactional
    public SecurityIncident createAutoIncident(
            String title,
            String description,
            SecuritySeverity severity,
            Long tenantId,
            String affectedResource) {
        String incidentNum = generateIncidentNumber();
        SecurityIncident incident = SecurityIncident.builder()
                .incidentNumber(incidentNum)
                .title(title)
                .description(description)
                .severity(severity != null ? severity : SecuritySeverity.HIGH)
                .status(SecurityIncidentStatus.OPEN)
                .tenantId(tenantId)
                .affectedResource(affectedResource)
                .actionsTaken("Automated threat detection triggered incident creation.")
                .build();

        SecurityIncident saved = incidentRepository.save(incident);
        log.warn("[AUTO-INCIDENT] number={} title={} severity={}",
                saved.getIncidentNumber(), saved.getTitle(), saved.getSeverity());
        return saved;
    }

    @Transactional
    public SecurityIncident updateStatus(
            Long id,
            SecurityIncidentStatus newStatus,
            String actionsTaken,
            String resolutionNotes) {
        SecurityIncident incident = incidentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Security incident not found with id: " + id));

        incident.setStatus(newStatus);
        if (actionsTaken != null && !actionsTaken.isBlank()) {
            incident.setActionsTaken(actionsTaken);
        }
        if (resolutionNotes != null && !resolutionNotes.isBlank()) {
            incident.setResolutionNotes(resolutionNotes);
        }
        if (newStatus == SecurityIncidentStatus.RESOLVED || newStatus == SecurityIncidentStatus.CLOSED) {
            incident.setResolvedAt(Instant.now());
        }
        SecurityIncident updated = incidentRepository.save(incident);
        log.info("[SECURITY INCIDENT UPDATED] number={} status={}", updated.getIncidentNumber(), updated.getStatus());
        return updated;
    }

    @Transactional
    public SecurityIncident assignInvestigator(Long id, String investigatorEmail) {
        SecurityIncident incident = incidentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Security incident not found with id: " + id));

        incident.setAssignedInvestigator(investigatorEmail);
        if (incident.getStatus() == SecurityIncidentStatus.OPEN) {
            incident.setStatus(SecurityIncidentStatus.INVESTIGATING);
        }
        return incidentRepository.save(incident);
    }

    public Page<SecurityIncidentResponse> getIncidents(Pageable pageable) {
        return incidentRepository.findAll(pageable).map(this::toResponse);
    }

    public Page<SecurityIncidentResponse> getIncidentsByStatus(SecurityIncidentStatus status, Pageable pageable) {
        return incidentRepository.findByStatus(status, pageable).map(this::toResponse);
    }

    public List<SecurityIncidentResponse> getActiveIncidents() {
        return incidentRepository.findByStatusNot(SecurityIncidentStatus.CLOSED)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public SecurityIncidentResponse getIncidentById(Long id) {
        return incidentRepository.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Security incident not found with id: " + id));
    }

    public long getOpenIncidentCount() {
        return incidentRepository.countByStatus(SecurityIncidentStatus.OPEN) +
                incidentRepository.countByStatus(SecurityIncidentStatus.INVESTIGATING);
    }

    public SecurityIncidentResponse toResponse(SecurityIncident incident) {
        return new SecurityIncidentResponse(
                incident.getId(),
                incident.getIncidentNumber(),
                incident.getTitle(),
                incident.getDescription(),
                incident.getSeverity(),
                incident.getStatus(),
                incident.getTenantId(),
                incident.getAffectedResource(),
                incident.getAssignedInvestigator(),
                incident.getActionsTaken(),
                incident.getResolutionNotes(),
                incident.getCreatedAt(),
                incident.getUpdatedAt(),
                incident.getResolvedAt());
    }

    private String generateIncidentNumber() {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return "SEC-" + System.currentTimeMillis() % 1000000 + "-" + suffix;
    }
}
