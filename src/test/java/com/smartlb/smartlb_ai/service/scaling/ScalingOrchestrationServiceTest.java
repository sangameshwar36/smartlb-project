package com.smartlb.smartlb_ai.service.scaling;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.scaling.ScalingDecision;
import com.smartlb.smartlb_ai.dto.scaling.ScalingExecutionResult;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.ScalingEvent;
import com.smartlb.smartlb_ai.entity.ScalingPolicy;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.ScalingDecisionType;
import com.smartlb.smartlb_ai.enums.ScalingOperationStatus;
import com.smartlb.smartlb_ai.enums.ScalingTriggerType;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.ScalingEventRepository;
import com.smartlb.smartlb_ai.repository.ScalingPolicyRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.infrastructure.SimulationContainerAdapter;
import com.smartlb.smartlb_ai.service.ml.WorkloadPredictionService;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import com.smartlb.smartlb_ai.service.telemetry.TelemetryCollectorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("ScalingOrchestrationService Unit Tests")
class ScalingOrchestrationServiceTest {

    @Mock
    private WebsiteRepository websiteRepository;

    @Mock
    private BackendServerRepository backendServerRepository;

    @Mock
    private ScalingPolicyRepository scalingPolicyRepository;

    @Mock
    private ScalingEventRepository scalingEventRepository;

    @Mock
    private ScalingDecisionEngine decisionEngine;

    @Mock
    private TelemetryCollectorService telemetryCollectorService;

    @Mock
    private WorkloadPredictionService workloadPredictionService;

    private SmartLbProperties properties;
    private SimulationContainerAdapter containerAdapter;
    private BackendStateTracker backendStateTracker;
    private ScalingOrchestrationService orchestrationService;

    private Tenant tenant;
    private Website website;
    private ScalingPolicy policy;

    @BeforeEach
    void setUp() {
        properties = new SmartLbProperties();
        properties.getScaling().setDrainTimeoutSeconds(1); // 1s for fast tests
        properties.getScaling().setMaxReplicasPerTenant(10);
        properties.getScaling().setGlobalMaxReplicas(50);

        containerAdapter = new SimulationContainerAdapter();
        containerAdapter.clear();
        backendStateTracker = new BackendStateTracker();

        orchestrationService = new ScalingOrchestrationService(
            properties,
            websiteRepository,
            backendServerRepository,
            scalingPolicyRepository,
            scalingEventRepository,
            decisionEngine,
            containerAdapter,
            backendStateTracker,
            telemetryCollectorService,
            workloadPredictionService
        );

        tenant = new Tenant();
        tenant.setId(1L);
        tenant.setName("Test Tenant");

        website = new Website();
        website.setId(10L);
        website.setTenant(tenant);
        website.setStatus(WebsiteStatus.ACTIVE);

        policy = new ScalingPolicy();
        policy.setId(100L);
        policy.setWebsite(website);
        policy.setMinReplicas(1);
        policy.setMaxReplicas(5);
        policy.setDesiredReplicas(1);

        when(websiteRepository.findById(10L)).thenReturn(Optional.of(website));
        when(scalingPolicyRepository.findByWebsite(website)).thenReturn(Optional.of(policy));
        when(scalingEventRepository.save(any(ScalingEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(scalingPolicyRepository.save(any(ScalingPolicy.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    @DisplayName("Should successfully execute scale-up and register healthy instance")
    void testSuccessfulScaleUp() {
        BackendServer server1 = BackendServer.builder()
            .id(101L)
            .website(website)
            .name("server-1")
            .host("127.0.0.1")
            .port(8081)
            .enabled(true)
            .healthStatus(HealthStatus.HEALTHY)
            .build();

        when(backendServerRepository.findByWebsite(website)).thenReturn(List.of(server1));
        when(backendServerRepository.countByWebsite_TenantAndEnabledTrue(tenant)).thenReturn(1L);
        when(backendServerRepository.count()).thenReturn(5L);

        // Decision engine returns SCALE_UP from 1 to 2 replicas
        ScalingDecision decision = ScalingDecision.scaleUp(
            1, 2, "High request rate", ScalingTriggerType.REACTIVE, 25.0, null
        );
        when(decisionEngine.evaluate(any())).thenReturn(decision);

        when(backendServerRepository.save(any(BackendServer.class))).thenAnswer(invocation -> {
            BackendServer s = invocation.getArgument(0);
            if (s.getId() == null) {
                s.setId(102L);
            }
            return s;
        });

        ScalingExecutionResult result = orchestrationService.evaluateAndScale(10L);

        assertThat(result.status()).isEqualTo(ScalingOperationStatus.SUCCEEDED);
        assertThat(result.initialReplicas()).isEqualTo(1);
        assertThat(result.finalReplicas()).isEqualTo(2);

        // Verify container was created
        assertThat(containerAdapter.listInstances(10L)).hasSize(1);
        // Verify server was persisted and state tracker initialized
        verify(backendServerRepository).save(any(BackendServer.class));
        assertThat(backendStateTracker.contains(102L)).isTrue();
    }

    @Test
    @DisplayName("Should abort scale-up and record failure when container startup fails")
    void testScaleUpStartupFailureHandling() {
        BackendServer server1 = BackendServer.builder()
            .id(101L)
            .website(website)
            .name("server-1")
            .host("127.0.0.1")
            .port(8081)
            .enabled(true)
            .healthStatus(HealthStatus.HEALTHY)
            .build();

        when(backendServerRepository.findByWebsite(website)).thenReturn(List.of(server1));
        when(backendServerRepository.countByWebsite_TenantAndEnabledTrue(tenant)).thenReturn(1L);
        when(backendServerRepository.count()).thenReturn(5L);

        ScalingDecision decision = ScalingDecision.scaleUp(
            1, 2, "Workload surge", ScalingTriggerType.PREDICTIVE, 10.0, 30.0
        );
        when(decisionEngine.evaluate(any())).thenReturn(decision);

        // Injected startup failure
        containerAdapter.setSimulateStartupFailure(true);

        ScalingExecutionResult result = orchestrationService.evaluateAndScale(10L);

        assertThat(result.status()).isEqualTo(ScalingOperationStatus.FAILED);
        assertThat(result.finalReplicas()).isEqualTo(1); // Preserves existing replica!
    }

    @Test
    @DisplayName("Should block scale-up when tenant replica quota is exceeded")
    void testTenantReplicaQuotaEnforcement() {
        BackendServer server1 = BackendServer.builder()
            .id(101L)
            .website(website)
            .name("server-1")
            .host("127.0.0.1")
            .port(8081)
            .enabled(true)
            .healthStatus(HealthStatus.HEALTHY)
            .build();

        when(backendServerRepository.findByWebsite(website)).thenReturn(List.of(server1));
        // Tenant quota is 10, already at 10
        when(backendServerRepository.countByWebsite_TenantAndEnabledTrue(tenant)).thenReturn(10L);

        ScalingDecision decision = ScalingDecision.scaleUp(
            1, 2, "Surge", ScalingTriggerType.REACTIVE, 30.0, null
        );
        when(decisionEngine.evaluate(any())).thenReturn(decision);

        ScalingExecutionResult result = orchestrationService.evaluateAndScale(10L);

        assertThat(result.status()).isEqualTo(ScalingOperationStatus.FAILED);
        assertThat(result.message()).contains("Tenant replica limit (10) exceeded");
        assertThat(containerAdapter.listInstances(10L)).isEmpty();
    }

    @Test
    @DisplayName("Should gracefully drain in-flight requests and execute safe scale-down")
    void testSafeScaleDownWithDraining() {
        BackendServer s1 = BackendServer.builder().id(101L).website(website).name("s1").host("127.0.0.1").port(8081).enabled(true).healthStatus(HealthStatus.HEALTHY).build();
        BackendServer s2 = BackendServer.builder().id(102L).website(website).name("s2").host("127.0.0.1").port(8082).enabled(true).healthStatus(HealthStatus.HEALTHY).build();

        when(backendServerRepository.findByWebsite(website)).thenReturn(new ArrayList<>(List.of(s1, s2)));
        backendStateTracker.getOrCreate(s1);
        backendStateTracker.getOrCreate(s2);

        // Simulate 0 active requests on s2
        assertThat(backendStateTracker.getActiveRequests(102L)).isEqualTo(0);

        ScalingDecision decision = ScalingDecision.scaleDown(
            2, 1, "Load low", ScalingTriggerType.REACTIVE, 1.0
        );
        when(decisionEngine.evaluate(any())).thenReturn(decision);
        when(backendServerRepository.save(any(BackendServer.class))).thenAnswer(i -> i.getArgument(0));

        ScalingExecutionResult result = orchestrationService.evaluateAndScale(10L);

        assertThat(result.status()).isEqualTo(ScalingOperationStatus.SUCCEEDED);
        assertThat(result.initialReplicas()).isEqualTo(2);
        assertThat(result.finalReplicas()).isEqualTo(1);
        verify(backendServerRepository).delete(any(BackendServer.class));
    }

    @Test
    @DisplayName("Should abort scale-down if candidate active requests fail to drain within timeout")
    void testScaleDownAbortsOnDrainTimeout() {
        BackendServer s1 = BackendServer.builder().id(101L).website(website).name("s1").host("127.0.0.1").port(8081).enabled(true).healthStatus(HealthStatus.HEALTHY).build();
        BackendServer s2 = BackendServer.builder().id(102L).website(website).name("s2").host("127.0.0.1").port(8082).enabled(true).healthStatus(HealthStatus.HEALTHY).build();

        when(backendServerRepository.findByWebsite(website)).thenReturn(new ArrayList<>(List.of(s1, s2)));
        backendStateTracker.getOrCreate(s1);
        backendStateTracker.getOrCreate(s2);

        // Simulate ongoing in-flight requests on all candidate backends
        backendStateTracker.incrementActiveRequests(101L);
        backendStateTracker.incrementActiveRequests(102L);

        ScalingDecision decision = ScalingDecision.scaleDown(
            2, 1, "Load low", ScalingTriggerType.REACTIVE, 1.0
        );
        when(decisionEngine.evaluate(any())).thenReturn(decision);
        when(backendServerRepository.save(any(BackendServer.class))).thenAnswer(i -> i.getArgument(0));

        ScalingExecutionResult result = orchestrationService.evaluateAndScale(10L);

        // Must abort and cancel to preserve active traffic!
        assertThat(result.status()).isEqualTo(ScalingOperationStatus.CANCELLED);
        assertThat(result.message()).contains("Scale-down aborted due to active request drain timeout");
        // Verify candidate s1 was disabled then re-enabled after drain timeout
        verify(backendServerRepository, atLeast(2)).save(s1);
        assertThat(s1.isEnabled()).isTrue();
        // Server was NOT deleted
        verify(backendServerRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Should never terminate final healthy backend instance")
    void testNeverTerminateFinalHealthyBackend() {
        BackendServer s1 = BackendServer.builder().id(101L).website(website).name("s1").host("127.0.0.1").port(8081).enabled(true).healthStatus(HealthStatus.HEALTHY).build();
        when(backendServerRepository.findByWebsite(website)).thenReturn(List.of(s1));

        ScalingDecision decision = ScalingDecision.scaleDown(
            1, 0, "Idle", ScalingTriggerType.REACTIVE, 0.0
        );
        when(decisionEngine.evaluate(any())).thenReturn(decision);

        ScalingExecutionResult result = orchestrationService.evaluateAndScale(10L);

        assertThat(result.status()).isEqualTo(ScalingOperationStatus.CANCELLED);
        assertThat(result.message()).contains("cannot reduce healthy count below minimum");
        verify(backendServerRepository, never()).delete(any());
    }
}
