package com.smartlb.smartlb_ai.service.governance;

import com.smartlb.smartlb_ai.dto.governance.SecurityEventResponse;
import com.smartlb.smartlb_ai.entity.SecurityEvent;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.SecurityEventType;
import com.smartlb.smartlb_ai.enums.SecuritySeverity;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.SecurityEventRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

@Service
@Slf4j
public class SecurityMonitoringService {

    private static final int FAILED_LOGIN_THRESHOLD = 5;
    private static final Duration FAILED_LOGIN_WINDOW = Duration.ofMinutes(5);

    private final SecurityEventRepository securityEventRepository;
    private final SecurityIncidentService securityIncidentService;
    private final AuditLoggingService auditLoggingService;

    // Sliding window of failed logins by email or IP
    private final ConcurrentHashMap<String, Deque<Instant>> failedLoginWindows = new ConcurrentHashMap<>();

    @Autowired
    public SecurityMonitoringService(
            SecurityEventRepository securityEventRepository,
            SecurityIncidentService securityIncidentService,
            AuditLoggingService auditLoggingService) {
        this.securityEventRepository = securityEventRepository;
        this.securityIncidentService = securityIncidentService;
        this.auditLoggingService = auditLoggingService;
    }

    @Transactional
    public SecurityEvent recordSecurityEvent(
            SecurityEventType eventType,
            SecuritySeverity severity,
            String sourceIp,
            String actorEmail,
            Long tenantId,
            String details) {
        SecurityEvent event = SecurityEvent.builder()
                .timestamp(Instant.now())
                .eventType(eventType)
                .severity(severity)
                .sourceIp(sourceIp)
                .actorEmail(actorEmail)
                .tenantId(tenantId)
                .details(details)
                .resolved(false)
                .build();

        SecurityEvent saved = securityEventRepository.save(event);
        log.warn("[SECURITY EVENT] type={} severity={} actor={} ip={}",
                saved.getEventType(), saved.getSeverity(), saved.getActorEmail(), saved.getSourceIp());

        // Also record in central immutable audit log
        auditLoggingService.logEvent(
                AuditCategory.SECURITY,
                "SECURITY_EVENT_" + saved.getEventType().name(),
                saved.getActorEmail(),
                "SYSTEM",
                null,
                saved.getTenantId(),
                "SecurityEvent",
                String.valueOf(saved.getId()),
                AuditStatus.FAILURE,
                Map.of("severity", saved.getSeverity().name(), "details", saved.getDetails()),
                saved.getSourceIp(),
                null);

        return saved;
    }

    @Transactional
    public void recordFailedLogin(String email, String ip, Long tenantId) {
        String key = (email != null && !email.isBlank()) ? email.toLowerCase().trim() : (ip != null ? ip : "UNKNOWN");
        Instant now = Instant.now();

        Deque<Instant> window = failedLoginWindows.computeIfAbsent(key, k -> new ConcurrentLinkedDeque<>());
        window.addLast(now);

        // Evict expired entries outside the sliding window
        Instant cutoff = now.minus(FAILED_LOGIN_WINDOW);
        while (!window.isEmpty() && window.peekFirst().isBefore(cutoff)) {
            window.pollFirst();
        }

        int count = window.size();
        log.debug("Failed login recorded for {}: {} attempts in sliding window", key, count);

        if (count >= FAILED_LOGIN_THRESHOLD) {
            String details = String.format(
                    "Brute-force / credential-stuffing detected: %d failed login attempts within %d minutes for %s from IP %s",
                    count, FAILED_LOGIN_WINDOW.toMinutes(), key, ip);

            SecurityEvent event = recordSecurityEvent(
                    SecurityEventType.FAILED_LOGIN_SPIKE,
                    SecuritySeverity.HIGH,
                    ip,
                    email,
                    tenantId,
                    details);

            // Auto-open a high-severity security incident
            securityIncidentService.createAutoIncident(
                    "Automated Threat: Failed Login Spike on " + key,
                    details,
                    SecuritySeverity.HIGH,
                    tenantId,
                    "AuthenticationEndpoint");

            // Reset the window to avoid flooding events on every single subsequent failed
            // login
            window.clear();
        }
    }

    @Transactional
    public void recordCrossTenantViolation(String actorEmail, Long attemptedTenantId, Long actorTenantId,
            String resourcePath) {
        String details = String.format("Actor %s (tenant %s) attempted unauthorized access to tenant %s resource: %s",
                actorEmail, actorTenantId, attemptedTenantId, resourcePath);

        recordSecurityEvent(
                SecurityEventType.CROSS_TENANT_VIOLATION,
                SecuritySeverity.HIGH,
                null,
                actorEmail,
                actorTenantId,
                details);
    }

    @Transactional
    public void recordPrivilegeEscalationAttempt(String actorEmail, String requestedRole, String details) {
        String fullDetails = String.format("Actor %s attempted privilege escalation to role %s: %s",
                actorEmail, requestedRole, details);

        recordSecurityEvent(
                SecurityEventType.PRIVILEGE_ESCALATION_ATTEMPT,
                SecuritySeverity.CRITICAL,
                null,
                actorEmail,
                null,
                fullDetails);

        securityIncidentService.createAutoIncident(
                "Privilege Escalation Attempt by " + actorEmail,
                fullDetails,
                SecuritySeverity.CRITICAL,
                null,
                "RBAC");
    }

    @Transactional
    public SecurityEvent resolveSecurityEvent(Long eventId, String resolvedBy) {
        SecurityEvent event = securityEventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Security event not found with id: " + eventId));

        event.setResolved(true);
        event.setResolvedBy(resolvedBy != null ? resolvedBy : "ADMIN");
        event.setResolvedAt(Instant.now());

        SecurityEvent saved = securityEventRepository.save(event);
        log.info("[SECURITY EVENT RESOLVED] id={} resolvedBy={}", saved.getId(), saved.getResolvedBy());
        return saved;
    }

    public Page<SecurityEventResponse> getUnresolvedEvents(Pageable pageable) {
        return securityEventRepository.findByResolvedFalse(pageable).map(this::toResponse);
    }

    public Page<SecurityEventResponse> getAllEvents(Pageable pageable) {
        return securityEventRepository.findAll(pageable).map(this::toResponse);
    }

    public Page<SecurityEventResponse> getEventsBySeverity(SecuritySeverity severity, Pageable pageable) {
        return securityEventRepository.findBySeverity(severity, pageable).map(this::toResponse);
    }

    public long getUnresolvedCount() {
        return securityEventRepository.countByResolvedFalse();
    }

    public SecurityEventResponse toResponse(SecurityEvent e) {
        return new SecurityEventResponse(
                e.getId(),
                e.getTimestamp(),
                e.getEventType(),
                e.getSeverity(),
                e.getSourceIp(),
                e.getActorEmail(),
                e.getTenantId(),
                e.getDetails(),
                e.isResolved(),
                e.getResolvedBy(),
                e.getResolvedAt());
    }
}
