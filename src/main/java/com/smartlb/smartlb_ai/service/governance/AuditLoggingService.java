package com.smartlb.smartlb_ai.service.governance;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.governance.AuditEventResponse;
import com.smartlb.smartlb_ai.entity.AuditEvent;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.repository.AuditEventRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;

@Service
@Slf4j
public class AuditLoggingService {

    private final AuditEventRepository auditEventRepository;
    private final ObjectMapper objectMapper;

    private static final Pattern SENSITIVE_KEY_PATTERN = Pattern.compile(
            "(?i).*(password|token|secret|key|cvv|authorization|auth|credential|pin).*");

    @Autowired
    public AuditLoggingService(AuditEventRepository auditEventRepository, @Autowired(required = false) ObjectMapper objectMapper) {
        this.auditEventRepository = auditEventRepository;
        this.objectMapper = (objectMapper != null) ? objectMapper : new ObjectMapper().findAndRegisterModules();
    }

    public AuditLoggingService(AuditEventRepository auditEventRepository) {
        this(auditEventRepository, null);
    }

    @Transactional
    public AuditEvent logEvent(
            AuditCategory category,
            String action,
            String actorEmail,
            String actorRole,
            Long actorId,
            Long tenantId,
            String resourceType,
            String resourceId,
            AuditStatus status,
            Map<String, Object> metadata,
            String sourceIp,
            String correlationId) {
        String eventId = "AUD-" + UUID.randomUUID().toString();
        String sanitizedJson = serializeAndSanitize(metadata);

        AuditEvent event = AuditEvent.builder()
                .eventId(eventId)
                .timestamp(Instant.now())
                .category(category != null ? category : AuditCategory.GOVERNANCE)
                .action(action != null ? action : "UNKNOWN_ACTION")
                .actorEmail(actorEmail != null ? actorEmail : "SYSTEM")
                .actorRole(actorRole != null ? actorRole : "SYSTEM")
                .actorId(actorId)
                .tenantId(tenantId)
                .resourceType(resourceType)
                .resourceId(resourceId)
                .status(status != null ? status : AuditStatus.SUCCESS)
                .sourceIp(sourceIp)
                .correlationId(correlationId)
                .metadataJson(sanitizedJson)
                .build();

        AuditEvent saved = auditEventRepository.save(event);
        log.info("[AUDIT] id={} category={} action={} actor={} status={}",
                saved.getEventId(), saved.getCategory(), saved.getAction(), saved.getActorEmail(), saved.getStatus());
        return saved;
    }

    public AuditEvent logEvent(
            AuditCategory category,
            String action,
            String actorEmail,
            String actorRole,
            Long tenantId,
            String resourceType,
            String resourceId,
            AuditStatus status,
            Map<String, Object> metadata) {
        return logEvent(category, action, actorEmail, actorRole, null, tenantId, resourceType, resourceId, status,
                metadata, null, null);
    }

    public Page<AuditEventResponse> getAuditLogs(
            AuditCategory category,
            Long tenantId,
            String actorEmail,
            Pageable pageable) {
        Page<AuditEvent> page;
        if (category != null) {
            page = auditEventRepository.findByCategory(category, pageable);
        } else if (tenantId != null) {
            page = auditEventRepository.findByTenantId(tenantId, pageable);
        } else if (actorEmail != null && !actorEmail.isBlank()) {
            page = auditEventRepository.findByActorEmail(actorEmail, pageable);
        } else {
            page = auditEventRepository.findAll(pageable);
        }
        return page.map(this::toResponse);
    }

    public List<AuditEventResponse> getRecentAuditLogs() {
        return auditEventRepository.findTop50ByOrderByTimestampDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public String exportToCsv(List<AuditEvent> events) {
        StringBuilder csv = new StringBuilder();
        csv.append(
                "EventId,Timestamp,Category,Action,ActorEmail,ActorRole,TenantId,ResourceType,ResourceId,Status,SourceIp\n");
        for (AuditEvent e : events) {
            csv.append(escapeCsv(e.getEventId())).append(",")
                    .append(escapeCsv(e.getTimestamp() != null ? e.getTimestamp().toString() : "")).append(",")
                    .append(escapeCsv(e.getCategory() != null ? e.getCategory().name() : "")).append(",")
                    .append(escapeCsv(e.getAction())).append(",")
                    .append(escapeCsv(e.getActorEmail())).append(",")
                    .append(escapeCsv(e.getActorRole())).append(",")
                    .append(e.getTenantId() != null ? e.getTenantId() : "").append(",")
                    .append(escapeCsv(e.getResourceType())).append(",")
                    .append(escapeCsv(e.getResourceId())).append(",")
                    .append(escapeCsv(e.getStatus() != null ? e.getStatus().name() : "")).append(",")
                    .append(escapeCsv(e.getSourceIp())).append("\n");
        }
        return csv.toString();
    }

    public String exportToJson(List<AuditEvent> events) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(
                    events.stream().map(this::toResponse).toList());
        } catch (JsonProcessingException e) {
            log.error("Failed to export audit logs to JSON", e);
            return "[]";
        }
    }

    public Map<String, Object> sanitizeMetadata(Map<String, Object> input) {
        if (input == null || input.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, Object> sanitized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : input.entrySet()) {
            String key = entry.getKey();
            if (key != null && SENSITIVE_KEY_PATTERN.matcher(key).matches()) {
                sanitized.put(key, "[REDACTED]");
            } else {
                sanitized.put(key, entry.getValue());
            }
        }
        return sanitized;
    }

    private String serializeAndSanitize(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return null;
        }
        try {
            Map<String, Object> sanitized = sanitizeMetadata(metadata);
            return objectMapper.writeValueAsString(sanitized);
        } catch (JsonProcessingException e) {
            log.warn("Failed to serialize audit metadata: {}", e.getMessage());
            return "{\"error\":\"serialization_failed\"}";
        }
    }

    public AuditEventResponse toResponse(AuditEvent e) {
        return new AuditEventResponse(
                e.getId(),
                e.getEventId(),
                e.getTimestamp(),
                e.getActorId(),
                e.getActorEmail(),
                e.getActorRole(),
                e.getTenantId(),
                e.getAction(),
                e.getCategory(),
                e.getResourceType(),
                e.getResourceId(),
                e.getStatus(),
                e.getSourceIp(),
                e.getCorrelationId(),
                e.getMetadataJson());
    }

    private String escapeCsv(String val) {
        if (val == null)
            return "";
        if (val.contains(",") || val.contains("\"") || val.contains("\n")) {
            return "\"" + val.replace("\"", "\"\"") + "\"";
        }
        return val;
    }
}
