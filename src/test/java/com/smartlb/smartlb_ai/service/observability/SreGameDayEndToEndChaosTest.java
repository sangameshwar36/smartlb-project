package com.smartlb.smartlb_ai.service.observability;

import com.smartlb.smartlb_ai.dto.governance.SecurityIncidentRequest;
import com.smartlb.smartlb_ai.dto.observability.GameDayScenario;
import com.smartlb.smartlb_ai.entity.AlertRecord;
import com.smartlb.smartlb_ai.entity.SecurityIncident;
import com.smartlb.smartlb_ai.enums.AlertSeverity;
import com.smartlb.smartlb_ai.enums.AlertType;
import com.smartlb.smartlb_ai.enums.SecurityIncidentStatus;
import com.smartlb.smartlb_ai.enums.SecuritySeverity;
import com.smartlb.smartlb_ai.repository.AlertRecordRepository;
import com.smartlb.smartlb_ai.repository.SecurityIncidentRepository;
import com.smartlb.smartlb_ai.service.alert.AlertingService;
import com.smartlb.smartlb_ai.service.governance.SecurityIncidentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Phase 6.10 Automated Integration Test Suite for SRE Game Day Chaos Drills.
 * Validates all 8 staging chaos failure scenarios, full incident state machine progression
 * (OPEN -> INVESTIGATING -> CONTAINED -> RESOLVED -> CLOSED), 15-minute alert deduplication,
 * and strict production environment lockout.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Phase 6.10 — SRE Game Day Chaos Scenarios & Incident State Machine Tests")
class SreGameDayEndToEndChaosTest {

    @Autowired
    private SreGameDaySimulationService simulationService;

    @Autowired
    private SecurityIncidentService incidentService;

    @Autowired
    private SecurityIncidentRepository incidentRepository;

    @Autowired
    private AlertingService alertingService;

    @Autowired
    private AlertRecordRepository alertRecordRepository;

    @BeforeEach
    void resetState() {
        ReflectionTestUtils.setField(simulationService, "activeProfile", "test");
    }

    @Test
    @DisplayName("Chaos Drill 1: Execute all 8 staging Game Day chaos scenarios with zero data loss")
    void executeAllEightStagingGameDayScenarios() {
        List<GameDayScenario.ScenarioDefinition> scenarios = simulationService.getScenarios();
        assertThat(scenarios).hasSize(8);

        List<String> expectedScenarioIds = List.of(
            "CUSTOMER_BACKEND_UNAVAILABLE",
            "BACKEND_HIGH_LATENCY",
            "POSTGRESQL_CONNECTION_PRESSURE",
            "REDIS_CACHE_DEGRADATION",
            "ML_SERVICE_FAILURE",
            "CONTAINER_CRASH_LOOP",
            "TRAFFIC_SPIKE_SATURATION",
            "CERTIFICATE_EXPIRATION_WARNING"
        );

        for (String scenarioId : expectedScenarioIds) {
            GameDayScenario.ExecutionResult result = simulationService.executeScenario(scenarioId);

            assertThat(result).isNotNull();
            assertThat(result.getScenarioId()).isEqualTo(scenarioId);
            assertThat(result.getStatus()).isEqualTo("COMPLETED");
            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getDataLossPercentage()).isEqualTo(0.0);
            assertThat(result.getMitigationTimeMs()).isLessThanOrEqualTo(3000);
            assertThat(result.getCustomerImpactAssessment()).contains("Zero customer-facing dropped requests");
        }
    }

    @Test
    @DisplayName("Incident State Machine: Complete progression OPEN -> INVESTIGATING -> CONTAINED -> RESOLVED -> CLOSED")
    void verifyIncidentStateMachineProgression() {
        // 1. OPEN
        SecurityIncidentRequest req = new SecurityIncidentRequest(
            "Chaos Game Day Outage",
            "Simulated database connection starvation drill",
            SecuritySeverity.HIGH,
            1L,
            "postgresql-primary",
            null,
            "Simulated fault injected"
        );
        SecurityIncident incident = incidentService.createIncident(req);
        assertThat(incident.getStatus()).isEqualTo(SecurityIncidentStatus.OPEN);
        assertThat(incident.getIncidentNumber()).isNotNull();

        // 2. INVESTIGATING
        incident = incidentService.assignInvestigator(incident.getId(), "sre-lead@smartlb.ai");
        assertThat(incident.getStatus()).isEqualTo(SecurityIncidentStatus.INVESTIGATING);
        assertThat(incident.getAssignedInvestigator()).isEqualTo("sre-lead@smartlb.ai");

        // 3. CONTAINED
        incident = incidentService.updateStatus(
            incident.getId(),
            SecurityIncidentStatus.CONTAINED,
            "Throttled non-critical tenant connections",
            "Load shed successfully"
        );
        assertThat(incident.getStatus()).isEqualTo(SecurityIncidentStatus.CONTAINED);

        // 4. RESOLVED
        incident = incidentService.updateStatus(
            incident.getId(),
            SecurityIncidentStatus.RESOLVED,
            "Restored pool size to normal bounds",
            "All health probes green"
        );
        assertThat(incident.getStatus()).isEqualTo(SecurityIncidentStatus.RESOLVED);
        assertThat(incident.getResolvedAt()).isNotNull();

        // 5. CLOSED
        incident = incidentService.updateStatus(
            incident.getId(),
            SecurityIncidentStatus.CLOSED,
            "Post-mortem documentation completed",
            "Game day drill closed"
        );
        assertThat(incident.getStatus()).isEqualTo(SecurityIncidentStatus.CLOSED);
    }

    @Test
    @DisplayName("Alert Cooldown: 15-minute deduplication suppresses duplicate alerts with same dedupKey")
    void verifyAlertDeduplicationAndCooldown() {
        String dedupKey = "chaos-drill-dedup-" + System.currentTimeMillis();

        // First alert
        AlertRecord alert1 = alertingService.createOrDeduplicateAlert(
            1L,
            null,
            AlertType.CAPACITY_LIMIT,
            AlertSeverity.WARNING,
            "Chaos Drill Alert",
            "High connection count",
            dedupKey
        );
        assertThat(alert1).isNotNull();
        assertThat(alert1.getId()).isNotNull();

        // Duplicate alert within 15-minute cooldown
        AlertRecord alert2 = alertingService.createOrDeduplicateAlert(
            1L,
            null,
            AlertType.CAPACITY_LIMIT,
            AlertSeverity.WARNING,
            "Chaos Drill Alert Repeat",
            "High connection count again",
            dedupKey
        );

        // Deduplication returns the existing record
        assertThat(alert2.getId()).isEqualTo(alert1.getId());
    }

    @Test
    @DisplayName("Production Safety Guard: All Game Day chaos drills are strictly blocked when profile is prod")
    void verifyStrictProductionLockout() {
        ReflectionTestUtils.setField(simulationService, "activeProfile", "prod");

        GameDayScenario.ExecutionResult result = simulationService.executeScenario("CUSTOMER_BACKEND_UNAVAILABLE");

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getStatus()).isEqualTo("BLOCKED_IN_PROD");
        assertThat(result.getCustomerImpactAssessment()).contains("Simulation blocked by safety guards");
    }
}
