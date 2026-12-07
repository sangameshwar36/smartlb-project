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
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.ScalingEventRepository;
import com.smartlb.smartlb_ai.repository.ScalingPolicyRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Service managing scaling policy configuration, status inspection, and history auditing
 * under strict multi-tenant authorization boundaries.
 */
@Service
public class ScalingPolicyService {

    private final SmartLbProperties properties;
    private final TenantAccessValidator accessValidator;
    private final ScalingPolicyRepository scalingPolicyRepository;
    private final ScalingEventRepository scalingEventRepository;
    private final BackendServerRepository backendServerRepository;
    private final ScalingOrchestrationService scalingOrchestrationService;

    public ScalingPolicyService(
        SmartLbProperties properties,
        TenantAccessValidator accessValidator,
        ScalingPolicyRepository scalingPolicyRepository,
        ScalingEventRepository scalingEventRepository,
        BackendServerRepository backendServerRepository,
        ScalingOrchestrationService scalingOrchestrationService
    ) {
        this.properties = properties;
        this.accessValidator = accessValidator;
        this.scalingPolicyRepository = scalingPolicyRepository;
        this.scalingEventRepository = scalingEventRepository;
        this.backendServerRepository = backendServerRepository;
        this.scalingOrchestrationService = scalingOrchestrationService;
    }

    /**
     * Retrieve scaling policy for a website, or create a default policy if not yet configured.
     */
    @Transactional
    public ScalingPolicyResponse getPolicy(Long tenantId, Long websiteId) {
        Website website = accessValidator.verifyAndGetWebsite(tenantId, websiteId);

        ScalingPolicy policy = scalingPolicyRepository.findByWebsite(website)
            .orElseGet(() -> createDefaultPolicy(website));

        return ScalingPolicyResponse.fromEntity(policy);
    }

    /**
     * Update or initialize scaling policy with validation.
     */
    @Transactional
    public ScalingPolicyResponse updatePolicy(Long tenantId, Long websiteId, ScalingPolicyRequest request) {
        Website website = accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        request.validate();

        ScalingPolicy policy = scalingPolicyRepository.findByWebsite(website)
            .orElseGet(() -> {
                ScalingPolicy p = new ScalingPolicy();
                p.setWebsite(website);
                return p;
            });

        policy.setMinReplicas(request.minReplicas());
        policy.setMaxReplicas(request.maxReplicas());
        if (request.desiredReplicas() != null) {
            policy.setDesiredReplicas(request.desiredReplicas());
        }
        policy.setScaleUpThresholdRps(request.scaleUpThresholdRps());
        policy.setScaleDownThresholdRps(request.scaleDownThresholdRps());
        policy.setScaleUpCooldownSeconds(request.scaleUpCooldownSeconds());
        policy.setScaleDownCooldownSeconds(request.scaleDownCooldownSeconds());
        policy.setTargetRpsPerReplica(request.targetRpsPerReplica());

        if (request.targetLatencyMs() != null) {
            policy.setTargetLatencyMs(request.targetLatencyMs());
        }
        if (request.predictionHorizonMinutes() != null) {
            policy.setPredictionHorizonMinutes(request.predictionHorizonMinutes());
        }
        if (request.predictiveScalingEnabled() != null) {
            policy.setPredictiveScalingEnabled(request.predictiveScalingEnabled());
        }
        if (request.reactiveScalingEnabled() != null) {
            policy.setReactiveScalingEnabled(request.reactiveScalingEnabled());
        }
        if (request.maxScaleUpBatch() != null) {
            policy.setMaxScaleUpBatch(request.maxScaleUpBatch());
        }
        if (request.maxScaleDownBatch() != null) {
            policy.setMaxScaleDownBatch(request.maxScaleDownBatch());
        }

        policy = scalingPolicyRepository.save(policy);
        return ScalingPolicyResponse.fromEntity(policy);
    }

    /**
     * Inspect current scaling status (healthy replicas, desired replicas, last event).
     */
    @Transactional(readOnly = true)
    public ScalingStatusResponse getStatus(Long tenantId, Long websiteId) {
        Website website = accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        Optional<ScalingPolicy> policyOpt = scalingPolicyRepository.findByWebsite(website);

        List<BackendServer> servers = backendServerRepository.findByWebsite(website);
        int running = (int) servers.stream().filter(BackendServer::isEnabled).count();
        int healthy = (int) servers.stream().filter(s -> s.isEnabled() && s.getHealthStatus() == HealthStatus.HEALTHY).count();

        int desired = policyOpt.map(ScalingPolicy::getDesiredReplicas).orElse(healthy);
        int min = policyOpt.map(ScalingPolicy::getMinReplicas).orElse(1);
        int max = policyOpt.map(ScalingPolicy::getMaxReplicas).orElse(5);

        Optional<ScalingEvent> lastEventOpt = scalingEventRepository.findTopByWebsiteIdOrderByCreatedAtDesc(websiteId);

        return new ScalingStatusResponse(
            websiteId,
            desired,
            running,
            healthy,
            min,
            max,
            lastEventOpt.map(e -> ScalingDecisionType.valueOf(e.getTriggerType().name().equals("PREDICTIVE") ? "SCALE_UP" : "SCALE_UP"))
                .orElse(ScalingDecisionType.NO_ACTION),
            lastEventOpt.map(ScalingEvent::getDecisionReason).orElse("No recent scaling activity"),
            lastEventOpt.map(ScalingEvent::getStatus).orElse(null),
            lastEventOpt.map(ScalingEvent::getCreatedAt).orElse(null)
        );
    }

    /**
     * Retrieve paginated history of auto-scaling operations.
     */
    @Transactional(readOnly = true)
    public PageResponse<ScalingEventResponse> getHistory(Long tenantId, Long websiteId, Pageable pageable) {
        accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        Page<ScalingEvent> page = scalingEventRepository.findByWebsiteIdOrderByCreatedAtDesc(websiteId, pageable);
        return PageResponse.of(page.map(ScalingEventResponse::fromEntity));
    }

    /**
     * On-demand manual trigger to evaluate scaling engine.
     */
    public ScalingExecutionResult triggerEvaluation(Long tenantId, Long websiteId) {
        accessValidator.verifyAndGetWebsite(tenantId, websiteId);
        return scalingOrchestrationService.evaluateAndScale(websiteId);
    }

    private ScalingPolicy createDefaultPolicy(Website website) {
        var sp = properties.getScaling();
        ScalingPolicy policy = new ScalingPolicy();
        policy.setWebsite(website);
        policy.setMinReplicas(sp.getDefaultMinReplicas());
        policy.setMaxReplicas(sp.getDefaultMaxReplicas());
        policy.setDesiredReplicas(sp.getDefaultMinReplicas());
        policy.setScaleUpThresholdRps(sp.getDefaultScaleUpThresholdRps());
        policy.setScaleDownThresholdRps(sp.getDefaultScaleDownThresholdRps());
        policy.setScaleUpCooldownSeconds(sp.getDefaultScaleUpCooldownSeconds());
        policy.setScaleDownCooldownSeconds(sp.getDefaultScaleDownCooldownSeconds());
        policy.setTargetRpsPerReplica(sp.getDefaultTargetRpsPerReplica());
        policy.setTargetLatencyMs(sp.getDefaultTargetLatencyMs());
        policy.setPredictionHorizonMinutes(sp.getDefaultPredictionHorizonMinutes());
        policy.setMaxScaleUpBatch(sp.getDefaultMaxScaleUpBatch());
        policy.setMaxScaleDownBatch(sp.getDefaultMaxScaleDownBatch());
        policy.setPredictiveScalingEnabled(true);
        policy.setReactiveScalingEnabled(true);
        return scalingPolicyRepository.save(policy);
    }
}
