package com.smartlb.smartlb_ai.service.aiops;

import com.smartlb.smartlb_ai.dto.aiops.*;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.exception.BadRequestException;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.EdgeRuleRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.canary.CanaryEvaluationService;
import com.smartlb.smartlb_ai.service.federation.MultiClusterFederationService;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import com.smartlb.smartlb_ai.service.ml.ModelEvaluationService;
import com.smartlb.smartlb_ai.service.scaling.ScalingOrchestrationService;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AutonomousSelfHealingService Unit Tests")
class AutonomousSelfHealingServiceTest {

    @Mock
    private BackendServerRepository backendServerRepository;
    @Mock
    private BackendStateTracker backendStateTracker;
    @Mock
    private WebsiteRepository websiteRepository;
    @Mock
    private ScalingOrchestrationService scalingOrchestrationService;
    @Mock
    private ModelEvaluationService modelEvaluationService;
    @Mock
    private CanaryEvaluationService canaryEvaluationService;
    @Mock
    private MultiClusterFederationService multiClusterFederationService;
    @Mock
    private EdgeRuleRepository edgeRuleRepository;
    @Mock
    private AuditLoggingService auditLoggingService;
    @Mock
    private TenantAccessValidator tenantAccessValidator;

    private AutonomousSelfHealingService selfHealingService;

    @BeforeEach
    void setUp() {
        selfHealingService = new AutonomousSelfHealingService(
            backendServerRepository,
            backendStateTracker,
            websiteRepository,
            scalingOrchestrationService,
            modelEvaluationService,
            canaryEvaluationService,
            multiClusterFederationService,
            edgeRuleRepository,
            auditLoggingService,
            tenantAccessValidator
        );
    }

    @Test
    @DisplayName("getAutonomyPolicy and updateAutonomyPolicy enforce tenant access and persistence")
    void testPolicyManagement() {
        AutonomyPolicyDto policy = selfHealingService.getAutonomyPolicy(1L);
        assertThat(policy).isNotNull();
        assertThat(policy.mode()).isEqualTo(AutonomyMode.APPROVAL_REQUIRED);

        AutonomyPolicyDto updated = AutonomyPolicyDto.builder()
            .tenantId(1L)
            .mode(AutonomyMode.AUTONOMOUS_BOUNDED)
            .cooldownSeconds(120)
            .maxBlastRadiusPct(20)
            .autoRollbackOnFailure(true)
            .allowedPlaybooks(Set.of(PlaybookType.UPSTREAM_POOL_DEGRADATION, PlaybookType.CANARY_ERROR_SPIKE))
            .build();

        AutonomyPolicyDto result = selfHealingService.updateAutonomyPolicy(1L, updated);
        assertThat(result.mode()).isEqualTo(AutonomyMode.AUTONOMOUS_BOUNDED);
        assertThat(result.cooldownSeconds()).isEqualTo(120);

        verify(auditLoggingService).logEvent(any(), eq("AIOPS_POLICY_UPDATED"), any(), any(), any(), eq(1L), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("diagnoseIncidents correlates upstream degradation across health and distributed trace domains")
    void testDiagnoseUpstreamDegradation() {
        Website site = Website.builder().id(100L).domain("app.example.com").build();
        BackendServer healthyServer = BackendServer.builder().id(1L).host("10.0.0.1").port(8080).enabled(true).build();
        BackendServer degradedServer = BackendServer.builder().id(2L).host("10.0.0.2").port(8080).enabled(false).build();

        when(websiteRepository.findByTenantId(1L)).thenReturn(List.of(site));
        when(backendServerRepository.findByWebsiteId(100L)).thenReturn(List.of(healthyServer, degradedServer));

        List<AiOpsIncidentDto> incidents = selfHealingService.diagnoseIncidents(1L);
        assertThat(incidents).hasSize(1);

        AiOpsIncidentDto incident = incidents.get(0);
        assertThat(incident.hypothesis().recommendedPlaybook()).isEqualTo(PlaybookType.UPSTREAM_POOL_DEGRADATION);
        assertThat(incident.hypothesis().correlatedDomains()).contains("BACKEND_HEALTH", "DISTRIBUTED_TRACE");
        assertThat(incident.hypothesis().confidenceScore()).isGreaterThan(0.90);
    }

    @Test
    @DisplayName("executeRemediation enforces playbook whitelist restrictions")
    void testPlaybookWhitelistEnforcement() {
        AutonomyPolicyDto restricted = AutonomyPolicyDto.builder()
            .tenantId(1L)
            .mode(AutonomyMode.APPROVAL_REQUIRED)
            .cooldownSeconds(300)
            .maxBlastRadiusPct(25)
            .autoRollbackOnFailure(true)
            .allowedPlaybooks(Set.of(PlaybookType.UPSTREAM_POOL_DEGRADATION))
            .build();
        selfHealingService.updateAutonomyPolicy(1L, restricted);

        AiOpsIncidentDto sim = selfHealingService.simulateIncident(1L, SimulateIncidentRequest.builder()
            .playbook(PlaybookType.CANARY_ERROR_SPIKE)
            .build());

        assertThatThrownBy(() -> selfHealingService.executeRemediation(1L, RemediationExecutionRequest.builder()
            .incidentId(sim.incidentId())
            .approvedBy("admin")
            .build()))
            .isInstanceOf(BadRequestException.class)
            .hasMessageContaining("not permitted by tenant autonomy policy");
    }

    @Test
    @DisplayName("executeRemediation performs automated rollback when post-check verification fails")
    void testAutomatedRollbackOnFailure() {
        selfHealingService.setForceSimulatedPostCheckFailure(true);

        AiOpsIncidentDto sim = selfHealingService.simulateIncident(1L, SimulateIncidentRequest.builder()
            .playbook(PlaybookType.CANARY_ERROR_SPIKE)
            .build());

        RemediationExecutionResult result = selfHealingService.executeRemediation(1L, RemediationExecutionRequest.builder()
            .incidentId(sim.incidentId())
            .approvedBy("admin")
            .forceExecute(true)
            .build());

        assertThat(result.status()).isEqualTo(RemediationStatus.ROLLED_BACK);
        assertThat(result.rollbackTriggered()).isTrue();
        assertThat(result.message()).contains("Safe automated rollback triggered");
    }

    @Test
    @DisplayName("executeRemediation resolves incident successfully and enforces cooldown lock on repeat")
    void testSuccessfulExecutionAndCooldownLock() {
        selfHealingService.setForceSimulatedPostCheckFailure(false);

        AiOpsIncidentDto sim = selfHealingService.simulateIncident(1L, SimulateIncidentRequest.builder()
            .playbook(PlaybookType.UPSTREAM_POOL_DEGRADATION)
            .build());

        RemediationExecutionResult result = selfHealingService.executeRemediation(1L, RemediationExecutionRequest.builder()
            .incidentId(sim.incidentId())
            .approvedBy("admin")
            .forceExecute(true)
            .build());

        assertThat(result.status()).isEqualTo(RemediationStatus.RESOLVED);
        assertThat(result.rollbackTriggered()).isFalse();

        // Repeat without forceExecute should hit cooldown lock
        assertThatThrownBy(() -> selfHealingService.executeRemediation(1L, RemediationExecutionRequest.builder()
            .incidentId(sim.incidentId())
            .approvedBy("admin")
            .forceExecute(false)
            .build()))
            .isInstanceOf(BadRequestException.class)
            .hasMessageContaining("cooldown safety lock");
    }
}
