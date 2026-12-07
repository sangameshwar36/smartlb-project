package com.smartlb.smartlb_ai.service.scaling;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.scaling.*;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.ScalingEvent;
import com.smartlb.smartlb_ai.entity.ScalingPolicy;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.ScalingDecisionType;
import com.smartlb.smartlb_ai.enums.ScalingOperationStatus;
import com.smartlb.smartlb_ai.enums.ScalingTriggerType;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.ScalingEventRepository;
import com.smartlb.smartlb_ai.repository.ScalingPolicyRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ScalingPolicyService Unit Tests")
class ScalingPolicyServiceTest {

    @Mock
    private TenantAccessValidator accessValidator;

    @Mock
    private ScalingPolicyRepository scalingPolicyRepository;

    @Mock
    private ScalingEventRepository scalingEventRepository;

    @Mock
    private BackendServerRepository backendServerRepository;

    @Mock
    private ScalingOrchestrationService scalingOrchestrationService;

    private SmartLbProperties properties;
    private ScalingPolicyService service;

    private Website website;
    private ScalingPolicy policy;

    @BeforeEach
    void setUp() {
        properties = new SmartLbProperties();
        service = new ScalingPolicyService(
            properties,
            accessValidator,
            scalingPolicyRepository,
            scalingEventRepository,
            backendServerRepository,
            scalingOrchestrationService
        );

        website = new Website();
        website.setId(10L);

        policy = new ScalingPolicy();
        policy.setId(1L);
        policy.setWebsite(website);
        policy.setMinReplicas(1);
        policy.setMaxReplicas(5);
        policy.setDesiredReplicas(2);
        policy.setScaleUpThresholdRps(20.0);
        policy.setScaleDownThresholdRps(5.0);
        policy.setScaleUpCooldownSeconds(180);
        policy.setScaleDownCooldownSeconds(300);
        policy.setTargetRpsPerReplica(10.0);
    }

    @Test
    @DisplayName("Should retrieve existing scaling policy for website")
    void testGetPolicyExisting() {
        when(accessValidator.verifyAndGetWebsite(1L, 10L)).thenReturn(website);
        when(scalingPolicyRepository.findByWebsite(website)).thenReturn(Optional.of(policy));

        ScalingPolicyResponse response = service.getPolicy(1L, 10L);

        assertThat(response).isNotNull();
        assertThat(response.minReplicas()).isEqualTo(1);
        assertThat(response.maxReplicas()).isEqualTo(5);
        assertThat(response.desiredReplicas()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should create default policy on getPolicy when none exists")
    void testGetPolicyCreatesDefault() {
        when(accessValidator.verifyAndGetWebsite(1L, 10L)).thenReturn(website);
        when(scalingPolicyRepository.findByWebsite(website)).thenReturn(Optional.empty());
        when(scalingPolicyRepository.save(any(ScalingPolicy.class))).thenAnswer(i -> {
            ScalingPolicy p = i.getArgument(0);
            p.setId(99L);
            return p;
        });

        ScalingPolicyResponse response = service.getPolicy(1L, 10L);

        assertThat(response).isNotNull();
        assertThat(response.minReplicas()).isEqualTo(properties.getScaling().getDefaultMinReplicas());
        assertThat(response.maxReplicas()).isEqualTo(properties.getScaling().getDefaultMaxReplicas());
    }

    @Test
    @DisplayName("Should validate and update scaling policy successfully")
    void testUpdatePolicySuccess() {
        when(accessValidator.verifyAndGetWebsite(1L, 10L)).thenReturn(website);
        when(scalingPolicyRepository.findByWebsite(website)).thenReturn(Optional.of(policy));
        when(scalingPolicyRepository.save(any(ScalingPolicy.class))).thenAnswer(i -> i.getArgument(0));

        ScalingPolicyRequest request = new ScalingPolicyRequest(
            2, 8, 3, 25.0, 8.0, 120, 240, 12.0, 200.0, 5, true, true, 3, 1
        );

        ScalingPolicyResponse response = service.updatePolicy(1L, 10L, request);

        assertThat(response.minReplicas()).isEqualTo(2);
        assertThat(response.maxReplicas()).isEqualTo(8);
        assertThat(response.desiredReplicas()).isEqualTo(3);
        assertThat(response.scaleUpThresholdRps()).isEqualTo(25.0);
    }

    @Test
    @DisplayName("Should reject policy update when maxReplicas is less than minReplicas")
    void testUpdatePolicyRejectsInvalidBounds() {
        when(accessValidator.verifyAndGetWebsite(1L, 10L)).thenReturn(website);

        ScalingPolicyRequest request = new ScalingPolicyRequest(
            5, 2, 3, 25.0, 8.0, 120, 240, 12.0, 200.0, 5, true, true, 2, 1
        );

        assertThatThrownBy(() -> service.updatePolicy(1L, 10L, request))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("cannot be less than minimum replicas");
    }

    @Test
    @DisplayName("Should reject policy update when scaleUpThreshold <= scaleDownThreshold")
    void testUpdatePolicyRejectsInvalidThresholds() {
        when(accessValidator.verifyAndGetWebsite(1L, 10L)).thenReturn(website);

        ScalingPolicyRequest request = new ScalingPolicyRequest(
            1, 5, 2, 5.0, 10.0, 120, 240, 12.0, 200.0, 5, true, true, 2, 1
        );

        assertThatThrownBy(() -> service.updatePolicy(1L, 10L, request))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("must be greater than scale-down threshold");
    }

    @Test
    @DisplayName("Should return accurate scaling status with healthy replicas and last event")
    void testGetStatus() {
        when(accessValidator.verifyAndGetWebsite(1L, 10L)).thenReturn(website);
        when(scalingPolicyRepository.findByWebsite(website)).thenReturn(Optional.of(policy));

        BackendServer s1 = BackendServer.builder().id(101L).enabled(true).healthStatus(HealthStatus.HEALTHY).build();
        BackendServer s2 = BackendServer.builder().id(102L).enabled(true).healthStatus(HealthStatus.UNHEALTHY).build();
        when(backendServerRepository.findByWebsite(website)).thenReturn(List.of(s1, s2));

        ScalingEvent event = ScalingEvent.builder()
            .websiteId(10L)
            .triggerType(ScalingTriggerType.REACTIVE)
            .decisionReason("Load spike")
            .status(ScalingOperationStatus.SUCCEEDED)
            .createdAt(Instant.now())
            .build();
        when(scalingEventRepository.findTopByWebsiteIdOrderByCreatedAtDesc(10L)).thenReturn(Optional.of(event));

        ScalingStatusResponse status = service.getStatus(1L, 10L);

        assertThat(status.websiteId()).isEqualTo(10L);
        assertThat(status.desiredReplicas()).isEqualTo(2);
        assertThat(status.runningReplicas()).isEqualTo(2);
        assertThat(status.healthyReplicas()).isEqualTo(1);
        assertThat(status.latestOperationStatus()).isEqualTo(ScalingOperationStatus.SUCCEEDED);
        assertThat(status.latestDecisionReason()).isEqualTo("Load spike");
    }

    @Test
    @DisplayName("Should return paginated scaling audit history")
    void testGetHistory() {
        when(accessValidator.verifyAndGetWebsite(1L, 10L)).thenReturn(website);

        ScalingEvent event = ScalingEvent.builder()
            .id(50L)
            .tenantId(1L)
            .websiteId(10L)
            .previousReplicas(2)
            .targetReplicas(4)
            .finalReplicas(4)
            .triggerType(ScalingTriggerType.PREDICTIVE)
            .decisionReason("Forecast surge")
            .status(ScalingOperationStatus.SUCCEEDED)
            .createdAt(Instant.now())
            .build();

        Pageable pageable = PageRequest.of(0, 10);
        when(scalingEventRepository.findByWebsiteIdOrderByCreatedAtDesc(10L, pageable))
            .thenReturn(new PageImpl<>(List.of(event), pageable, 1));

        PageResponse<ScalingEventResponse> history = service.getHistory(1L, 10L, pageable);

        assertThat(history.content()).hasSize(1);
        assertThat(history.content().get(0).triggerType()).isEqualTo(ScalingTriggerType.PREDICTIVE);
        assertThat(history.content().get(0).finalReplicas()).isEqualTo(4);
    }
}
