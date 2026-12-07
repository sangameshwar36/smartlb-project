package com.smartlb.smartlb_ai.service.healing;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.AnomalyCategory;
import com.smartlb.smartlb_ai.enums.AnomalyDetectionSource;
import com.smartlb.smartlb_ai.enums.AnomalySeverity;
import com.smartlb.smartlb_ai.enums.IncidentStatus;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.IncidentRepository;
import com.smartlb.smartlb_ai.repository.RecoveryExecutionRepository;
import com.smartlb.smartlb_ai.service.health.HealthCheckService;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IncidentResponseServiceTest {

    @Mock
    private IncidentRepository incidentRepository;

    @Mock
    private RecoveryExecutionRepository recoveryExecutionRepository;

    @Mock
    private BackendServerRepository backendServerRepository;

    @Mock
    private BackendStateTracker backendStateTracker;

    @Mock
    private HealthCheckService healthCheckService;

    private SmartLbProperties properties;
    private IncidentResponseService responseService;

    private Tenant tenant;
    private Website website;
    private BackendServer backend;

    @BeforeEach
    void setUp() {
        properties = new SmartLbProperties();
        properties.getSelfHealing().setEnabled(true);
        properties.getSelfHealing().setAutoMitigationEnabled(true);
        properties.getSelfHealing().setCooldownSeconds(60);

        responseService = new IncidentResponseService(
            properties,
            incidentRepository,
            recoveryExecutionRepository,
            backendServerRepository,
            backendStateTracker,
            healthCheckService,
            null
        );

        tenant = Tenant.builder().id(1L).name("Acme").slug("acme").build();
        website = Website.builder()
            .id(10L)
            .tenant(tenant)
            .name("Shop")
            .domain("shop.example.com")
            .build();

        backend = BackendServer.builder()
            .id(100L)
            .website(website)
            .name("node-1")
            .host("10.0.0.1")
            .port(8080)
            .build();
    }

    @Test
    void highLatencyAnomaly_createsIncidentAndExecutesCircuitBreak() {
        AnomalyRecord anomaly = AnomalyRecord.builder()
            .id(501L)
            .tenantId(1L)
            .websiteId(10L)
            .backendId(100L)
            .category(AnomalyCategory.BACKEND_PERFORMANCE)
            .severity(AnomalySeverity.CRITICAL)
            .detectionSource(AnomalyDetectionSource.RULE_BASED)
            .metricName("AVG_LATENCY_MS")
            .observedValue(850.0)
            .baselineValue(100.0)
            .deviationPercent(750.0)
            .explanation("Latency increased from 100ms to 850ms")
            .recommendedAction("CIRCUIT_BREAK")
            .detectedAt(Instant.now())
            .build();

        when(incidentRepository.findByWebsiteIdAndBackendIdAndCategoryAndStatusIn(any(), any(), any(), any()))
            .thenReturn(Optional.empty());
        when(incidentRepository.save(any(Incident.class))).thenAnswer(i -> {
            Incident inc = i.getArgument(0);
            inc.setId(1001L);
            return inc;
        });
        when(recoveryExecutionRepository.save(any(RecoveryExecution.class))).thenAnswer(i -> i.getArgument(0));

        responseService.handleAnomaly(anomaly, website, backend);

        // Verify circuit breaker tripped
        verify(backendStateTracker).tripCircuitBreaker(eq(100L), anyInt());

        // Verify incident saved
        ArgumentCaptor<Incident> captor = ArgumentCaptor.forClass(Incident.class);
        verify(incidentRepository, atLeastOnce()).save(captor.capture());
        Incident saved = captor.getValue();
        assertThat(saved.getWebsiteId()).isEqualTo(10L);
        assertThat(saved.getBackendId()).isEqualTo(100L);
        assertThat(saved.getSeverity()).isEqualTo(AnomalySeverity.CRITICAL);
    }

    @Test
    void acknowledgeWorkflow_updatesStatusAndActor() {
        Incident incident = Incident.builder()
            .id(88L)
            .tenantId(1L)
            .websiteId(10L)
            .status(IncidentStatus.OPEN)
            .build();

        when(incidentRepository.findById(88L)).thenReturn(Optional.of(incident));
        when(incidentRepository.save(any(Incident.class))).thenAnswer(i -> i.getArgument(0));

        Incident updated = responseService.acknowledgeIncident(1L, 88L, "alice");

        assertThat(updated.getStatus()).isEqualTo(IncidentStatus.ACKNOWLEDGED);
        assertThat(updated.getAcknowledgedBy()).isEqualTo("alice");
        assertThat(updated.getAcknowledgedAt()).isNotNull();
    }

    @Test
    void resolveWorkflow_updatesStatusAndNotes() {
        Incident incident = Incident.builder()
            .id(88L)
            .tenantId(1L)
            .websiteId(10L)
            .status(IncidentStatus.ACKNOWLEDGED)
            .build();

        when(incidentRepository.findById(88L)).thenReturn(Optional.of(incident));
        when(incidentRepository.save(any(Incident.class))).thenAnswer(i -> i.getArgument(0));

        Incident updated = responseService.resolveIncident(1L, 88L, "bob", "Backend pool capacity restored");

        assertThat(updated.getStatus()).isEqualTo(IncidentStatus.RESOLVED);
        assertThat(updated.getResolutionNotes()).isEqualTo("Backend pool capacity restored");
        assertThat(updated.getResolvedAt()).isNotNull();
    }
}
