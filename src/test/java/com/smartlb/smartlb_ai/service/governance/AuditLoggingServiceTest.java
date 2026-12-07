package com.smartlb.smartlb_ai.service.governance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.entity.AuditEvent;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.repository.AuditEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuditLoggingService Unit Tests")
class AuditLoggingServiceTest {

    @Mock
    private AuditEventRepository auditEventRepository;

    private AuditLoggingService auditLoggingService;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @BeforeEach
    void setUp() {
        auditLoggingService = new AuditLoggingService(auditEventRepository, objectMapper);
    }

    @Test
    @DisplayName("logEvent saves sanitized audit record with unique eventId")
    void logEvent_Success() {
        when(auditEventRepository.save(any(AuditEvent.class))).thenAnswer(i -> i.getArgument(0));

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("username", "admin@smartlb.ai");
        metadata.put("password", "SecretP@ss123");
        metadata.put("apiKey", "sk_live_9988776655");
        metadata.put("status", "ACTIVE");

        AuditEvent event = auditLoggingService.logEvent(
                AuditCategory.AUTHENTICATION,
                "USER_LOGIN",
                "admin@smartlb.ai",
                "ROLE_ADMIN",
                1L,
                10L,
                "User",
                "1",
                AuditStatus.SUCCESS,
                metadata,
                "127.0.0.1",
                "corr-12345");

        assertThat(event).isNotNull();
        assertThat(event.getEventId()).startsWith("AUD-");
        assertThat(event.getCategory()).isEqualTo(AuditCategory.AUTHENTICATION);
        assertThat(event.getMetadataJson()).contains("[REDACTED]");
        assertThat(event.getMetadataJson()).doesNotContain("SecretP@ss123");
        assertThat(event.getMetadataJson()).doesNotContain("sk_live_9988776655");
        assertThat(event.getMetadataJson()).contains("admin@smartlb.ai");

        verify(auditEventRepository).save(any(AuditEvent.class));
    }

    @Test
    @DisplayName("sanitizeMetadata redacts sensitive field names")
    void sanitizeMetadata_RedactsSensitiveFields() {
        Map<String, Object> input = new HashMap<>();
        input.put("user_password", "plaintextPass");
        input.put("jwt_token", "eyJhbGciOi...");
        input.put("client_secret", "supersecret");
        input.put("access_key", "AKIA...");
        input.put("card_cvv", "123");
        input.put("auth_header", "Bearer xyz");
        input.put("normalField", "regularValue");

        Map<String, Object> sanitized = auditLoggingService.sanitizeMetadata(input);

        assertThat(sanitized.get("user_password")).isEqualTo("[REDACTED]");
        assertThat(sanitized.get("jwt_token")).isEqualTo("[REDACTED]");
        assertThat(sanitized.get("client_secret")).isEqualTo("[REDACTED]");
        assertThat(sanitized.get("access_key")).isEqualTo("[REDACTED]");
        assertThat(sanitized.get("card_cvv")).isEqualTo("[REDACTED]");
        assertThat(sanitized.get("auth_header")).isEqualTo("[REDACTED]");
        assertThat(sanitized.get("normalField")).isEqualTo("regularValue");
    }

    @Test
    @DisplayName("exportToCsv exports audit events in valid CSV format")
    void exportToCsv_ValidFormat() {
        AuditEvent event = AuditEvent.builder()
                .eventId("AUD-TEST-1")
                .category(AuditCategory.GOVERNANCE)
                .action("POLICY_UPDATE")
                .actorEmail("sec@smartlb.ai")
                .actorRole("ROLE_ADMIN")
                .tenantId(5L)
                .resourceType("SecurityPolicy")
                .resourceId("AUTH_LOCKOUT")
                .status(AuditStatus.SUCCESS)
                .sourceIp("192.168.1.10")
                .build();

        String csv = auditLoggingService.exportToCsv(List.of(event));

        assertThat(csv).contains("EventId,Timestamp,Category,Action");
        assertThat(csv).contains("AUD-TEST-1");
        assertThat(csv).contains("POLICY_UPDATE");
        assertThat(csv).contains("sec@smartlb.ai");
    }
}
