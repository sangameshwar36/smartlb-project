package com.smartlb.smartlb_ai.service.alert;

import com.smartlb.smartlb_ai.dto.alert.AlertResponse;
import com.smartlb.smartlb_ai.entity.AlertRecord;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.AlertSeverity;
import com.smartlb.smartlb_ai.enums.AlertStatus;
import com.smartlb.smartlb_ai.enums.AlertType;
import com.smartlb.smartlb_ai.repository.AlertRecordRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AlertingService Unit Tests")
class AlertingServiceTest {

    @Mock
    private AlertRecordRepository alertRecordRepository;
    @Mock
    private TenantAccessValidator tenantAccessValidator;
    @Mock
    private WebsiteRepository websiteRepository;

    private AlertingService alertingService;

    @BeforeEach
    void setUp() {
        alertingService = new AlertingService(alertRecordRepository, tenantAccessValidator, websiteRepository);
    }

    @Test
    @DisplayName("createOrDeduplicateAlert creates new alert when no active duplicate exists")
    void testCreateNewAlert() {
        when(alertRecordRepository.findFirstByDeduplicationKeyOrderByCreatedAtDesc("SLA_BREACH:1:1:AVAILABILITY"))
            .thenReturn(Optional.empty());

        AlertRecord savedRecord = AlertRecord.builder()
            .id(101L)
            .tenantId(1L)
            .websiteId(5L)
            .alertType(AlertType.SLA_BREACH)
            .severity(AlertSeverity.CRITICAL)
            .status(AlertStatus.OPEN)
            .title("SLA Breach")
            .message("Availability dropped below target")
            .deduplicationKey("SLA_BREACH:1:1:AVAILABILITY")
            .createdAt(Instant.now())
            .build();

        when(alertRecordRepository.save(any(AlertRecord.class))).thenReturn(savedRecord);

        AlertRecord result = alertingService.createOrDeduplicateAlert(
            1L, 5L, AlertType.SLA_BREACH, AlertSeverity.CRITICAL,
            "SLA Breach", "Availability dropped below target", "SLA_BREACH:1:1:AVAILABILITY"
        );

        assertThat(result.getId()).isEqualTo(101L);
        assertThat(result.getStatus()).isEqualTo(AlertStatus.OPEN);
        verify(alertRecordRepository).save(any(AlertRecord.class));
    }

    @Test
    @DisplayName("createOrDeduplicateAlert suppresses duplicate when alert is currently OPEN")
    void testDeduplicateOpenAlert() {
        AlertRecord existing = AlertRecord.builder()
            .id(202L)
            .tenantId(1L)
            .websiteId(5L)
            .alertType(AlertType.LATENCY_EXCEEDED)
            .severity(AlertSeverity.WARNING)
            .status(AlertStatus.OPEN)
            .deduplicationKey("LATENCY:1:5")
            .createdAt(Instant.now().minusSeconds(60))
            .build();

        when(alertRecordRepository.findFirstByDeduplicationKeyOrderByCreatedAtDesc("LATENCY:1:5"))
            .thenReturn(Optional.of(existing));

        AlertRecord result = alertingService.createOrDeduplicateAlert(
            1L, 5L, AlertType.LATENCY_EXCEEDED, AlertSeverity.WARNING,
            "Latency High", "P95 exceeded 300ms", "LATENCY:1:5"
        );

        assertThat(result.getId()).isEqualTo(202L);
        verify(alertRecordRepository, never()).save(any(AlertRecord.class));
    }

    @Test
    @DisplayName("acknowledgeAlert updates status to ACKNOWLEDGED with user details")
    void testAcknowledgeAlert() {
        AlertRecord existing = AlertRecord.builder()
            .id(303L)
            .tenantId(1L)
            .status(AlertStatus.OPEN)
            .title("Test Alert")
            .message("Testing acknowledgment")
            .deduplicationKey("TEST:1")
            .createdAt(Instant.now())
            .build();

        when(alertRecordRepository.findByIdAndTenantId(303L, 1L)).thenReturn(Optional.of(existing));
        when(alertRecordRepository.save(any(AlertRecord.class))).thenAnswer(inv -> inv.getArgument(0));

        AlertResponse response = alertingService.acknowledgeAlert(1L, 303L, "admin@example.com");

        assertThat(response.getStatus()).isEqualTo(AlertStatus.ACKNOWLEDGED);
        assertThat(response.getAcknowledgedBy()).isEqualTo("admin@example.com");
        assertThat(response.getAcknowledgedAt()).isNotNull();
    }

    @Test
    @DisplayName("resolveAlert updates status to RESOLVED with notes")
    void testResolveAlert() {
        AlertRecord existing = AlertRecord.builder()
            .id(404L)
            .tenantId(1L)
            .status(AlertStatus.ACKNOWLEDGED)
            .title("Test Alert")
            .message("Testing resolution")
            .deduplicationKey("TEST:2")
            .createdAt(Instant.now())
            .build();

        when(alertRecordRepository.findByIdAndTenantId(404L, 1L)).thenReturn(Optional.of(existing));
        when(alertRecordRepository.save(any(AlertRecord.class))).thenAnswer(inv -> inv.getArgument(0));

        AlertResponse response = alertingService.resolveAlert(1L, 404L, "operator@example.com", "Auto-scaled backend capacity");

        assertThat(response.getStatus()).isEqualTo(AlertStatus.RESOLVED);
        assertThat(response.getResolvedBy()).isEqualTo("operator@example.com");
        assertThat(response.getResolutionNotes()).isEqualTo("Auto-scaled backend capacity");
        assertThat(response.getResolvedAt()).isNotNull();
    }
}

