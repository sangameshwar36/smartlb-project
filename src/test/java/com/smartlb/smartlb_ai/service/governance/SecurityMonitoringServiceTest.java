package com.smartlb.smartlb_ai.service.governance;

import com.smartlb.smartlb_ai.entity.SecurityEvent;
import com.smartlb.smartlb_ai.entity.SecurityIncident;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.SecurityEventType;
import com.smartlb.smartlb_ai.enums.SecuritySeverity;
import com.smartlb.smartlb_ai.repository.SecurityEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("SecurityMonitoringService Unit Tests")
class SecurityMonitoringServiceTest {

    @Mock
    private SecurityEventRepository securityEventRepository;

    @Mock
    private SecurityIncidentService securityIncidentService;

    @Mock
    private AuditLoggingService auditLoggingService;

    private SecurityMonitoringService securityMonitoringService;

    @BeforeEach
    void setUp() {
        securityMonitoringService = new SecurityMonitoringService(
                securityEventRepository,
                securityIncidentService,
                auditLoggingService);
    }

    @Test
    @DisplayName("recordSecurityEvent logs event and registers audit record")
    void recordSecurityEvent_Success() {
        when(securityEventRepository.save(any(SecurityEvent.class))).thenAnswer(i -> {
            SecurityEvent e = i.getArgument(0);
            e.setId(100L);
            return e;
        });

        SecurityEvent event = securityMonitoringService.recordSecurityEvent(
                SecurityEventType.POLICY_VIOLATION,
                SecuritySeverity.MEDIUM,
                "10.0.0.1",
                "attacker@domain.com",
                12L,
                "Invalid rate limit request");

        assertThat(event).isNotNull();
        assertThat(event.getId()).isEqualTo(100L);
        assertThat(event.getEventType()).isEqualTo(SecurityEventType.POLICY_VIOLATION);
        assertThat(event.isResolved()).isFalse();

        verify(auditLoggingService).logEvent(
                eq(AuditCategory.SECURITY),
                eq("SECURITY_EVENT_POLICY_VIOLATION"),
                eq("attacker@domain.com"),
                eq("SYSTEM"),
                isNull(),
                eq(12L),
                eq("SecurityEvent"),
                eq("100"),
                eq(AuditStatus.FAILURE),
                anyMap(),
                eq("10.0.0.1"),
                isNull());
    }

    @Test
    @DisplayName("5 consecutive failed logins trigger FAILED_LOGIN_SPIKE security event and auto security incident")
    void failedLoginSpike_TriggersIncident() {
        when(securityEventRepository.save(any(SecurityEvent.class))).thenAnswer(i -> {
            SecurityEvent e = i.getArgument(0);
            e.setId(200L);
            return e;
        });

        String victimEmail = "victim@smartlb.ai";
        String ip = "198.51.100.5";

        // Simulate 4 failed logins - no spike yet
        for (int i = 0; i < 4; i++) {
            securityMonitoringService.recordFailedLogin(victimEmail, ip, null);
        }
        verify(securityIncidentService, never()).createAutoIncident(anyString(), anyString(), any(), any(), any());

        // 5th failed login triggers threshold
        securityMonitoringService.recordFailedLogin(victimEmail, ip, null);

        verify(securityIncidentService, times(1)).createAutoIncident(
                contains("Failed Login Spike"),
                contains("Brute-force / credential-stuffing detected"),
                eq(SecuritySeverity.HIGH),
                isNull(),
                eq("AuthenticationEndpoint"));
    }

    @Test
    @DisplayName("resolveSecurityEvent sets resolved flag and records admin details")
    void resolveSecurityEvent_Success() {
        SecurityEvent event = SecurityEvent.builder()
                .id(50L)
                .eventType(SecurityEventType.CROSS_TENANT_VIOLATION)
                .severity(SecuritySeverity.HIGH)
                .resolved(false)
                .build();

        when(securityEventRepository.findById(50L)).thenReturn(Optional.of(event));
        when(securityEventRepository.save(any(SecurityEvent.class))).thenAnswer(i -> i.getArgument(0));

        SecurityEvent resolved = securityMonitoringService.resolveSecurityEvent(50L, "sec-admin@smartlb.ai");

        assertThat(resolved.isResolved()).isTrue();
        assertThat(resolved.getResolvedBy()).isEqualTo("sec-admin@smartlb.ai");
        assertThat(resolved.getResolvedAt()).isNotNull();
    }
}
