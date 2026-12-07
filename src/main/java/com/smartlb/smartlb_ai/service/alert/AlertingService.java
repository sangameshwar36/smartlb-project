package com.smartlb.smartlb_ai.service.alert;

import com.smartlb.smartlb_ai.dto.alert.AlertResponse;
import com.smartlb.smartlb_ai.entity.AlertRecord;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.AlertSeverity;
import com.smartlb.smartlb_ai.enums.AlertStatus;
import com.smartlb.smartlb_ai.enums.AlertType;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.AlertRecordRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AlertingService {

    private final AlertRecordRepository alertRecordRepository;
    private final TenantAccessValidator tenantAccessValidator;
    private final WebsiteRepository websiteRepository;

    private static final Duration ALERT_COOLDOWN = Duration.ofMinutes(15);

    /**
     * Create or deduplicate an operational or SLA alert.
     */
    @Transactional
    public AlertRecord createOrDeduplicateAlert(
        Long tenantId,
        Long websiteId,
        AlertType alertType,
        AlertSeverity severity,
        String title,
        String message,
        String deduplicationKey
    ) {
        // Check for existing active or recent alert with same deduplicationKey
        Optional<AlertRecord> existing = alertRecordRepository.findFirstByDeduplicationKeyOrderByCreatedAtDesc(deduplicationKey);
        if (existing.isPresent()) {
            AlertRecord alert = existing.get();
            // If alert is still open/acknowledged OR was created recently within cooldown
            boolean withinCooldown = alert.getCreatedAt() != null &&
                Duration.between(alert.getCreatedAt(), Instant.now()).compareTo(ALERT_COOLDOWN) < 0;

            if (alert.getStatus() != AlertStatus.RESOLVED || withinCooldown) {
                log.debug("Suppressing duplicate alert: key={}, existingId={}", deduplicationKey, alert.getId());
                return alert;
            }
        }

        AlertRecord newAlert = AlertRecord.builder()
            .tenantId(tenantId)
            .websiteId(websiteId)
            .alertType(alertType)
            .severity(severity)
            .status(AlertStatus.OPEN)
            .title(title)
            .message(message)
            .deduplicationKey(deduplicationKey)
            .build();

        AlertRecord saved = alertRecordRepository.save(newAlert);
        log.warn("Operational Alert created: id={}, tenantId={}, type={}, severity={}, title={}",
            saved.getId(), tenantId, alertType, severity, title);
        return saved;
    }

    /**
     * Acknowledge an alert.
     */
    @Transactional
    public AlertResponse acknowledgeAlert(Long tenantId, Long alertId, String username) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        AlertRecord alert = alertRecordRepository.findByIdAndTenantId(alertId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Alert not found with id: " + alertId));

        alert.setStatus(AlertStatus.ACKNOWLEDGED);
        alert.setAcknowledgedBy(username != null ? username : tenantAccessValidator.getCurrentUser().getEmail());
        alert.setAcknowledgedAt(Instant.now());

        AlertRecord saved = alertRecordRepository.save(alert);
        log.info("Alert acknowledged: id={}, by={}", alertId, alert.getAcknowledgedBy());
        return mapToResponse(saved);
    }

    /**
     * Resolve an alert.
     */
    @Transactional
    public AlertResponse resolveAlert(Long tenantId, Long alertId, String username, String resolutionNotes) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);
        AlertRecord alert = alertRecordRepository.findByIdAndTenantId(alertId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Alert not found with id: " + alertId));

        alert.setStatus(AlertStatus.RESOLVED);
        alert.setResolvedBy(username != null ? username : tenantAccessValidator.getCurrentUser().getEmail());
        alert.setResolvedAt(Instant.now());
        if (resolutionNotes != null && !resolutionNotes.isBlank()) {
            alert.setResolutionNotes(resolutionNotes.trim());
        }

        AlertRecord saved = alertRecordRepository.save(alert);
        log.info("Alert resolved: id={}, by={}", alertId, alert.getResolvedBy());
        return mapToResponse(saved);
    }

    /**
     * Query tenant alerts with optional status and severity filters.
     */
    @Transactional(readOnly = true)
    public Page<AlertResponse> getTenantAlerts(Long tenantId, AlertStatus status, AlertSeverity severity, Pageable pageable) {
        tenantAccessValidator.verifyAndGetTenant(tenantId);

        Page<AlertRecord> page;
        if (status != null && severity != null) {
            page = alertRecordRepository.findByTenantIdAndStatusAndSeverityOrderByCreatedAtDesc(tenantId, status, severity, pageable);
        } else if (status != null) {
            page = alertRecordRepository.findByTenantIdAndStatusOrderByCreatedAtDesc(tenantId, status, pageable);
        } else {
            page = alertRecordRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, pageable);
        }

        return page.map(this::mapToResponse);
    }

    public AlertResponse mapToResponse(AlertRecord alert) {
        String domain = null;
        if (alert.getWebsiteId() != null) {
            domain = websiteRepository.findById(alert.getWebsiteId())
                .map(Website::getDomain)
                .orElse(null);
        }

        return AlertResponse.builder()
            .id(alert.getId())
            .tenantId(alert.getTenantId())
            .websiteId(alert.getWebsiteId())
            .websiteDomain(domain)
            .alertType(alert.getAlertType())
            .severity(alert.getSeverity())
            .status(alert.getStatus())
            .title(alert.getTitle())
            .message(alert.getMessage())
            .deduplicationKey(alert.getDeduplicationKey())
            .acknowledgedBy(alert.getAcknowledgedBy())
            .acknowledgedAt(alert.getAcknowledgedAt())
            .resolvedBy(alert.getResolvedBy())
            .resolvedAt(alert.getResolvedAt())
            .resolutionNotes(alert.getResolutionNotes())
            .createdAt(alert.getCreatedAt())
            .updatedAt(alert.getUpdatedAt())
            .build();
    }
}

