package com.smartlb.smartlb_ai.service.scaling;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.repository.ScalingPolicyRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Scheduled background controller periodically evaluating scaling policies
 * across all active websites.
 */
@Component
public class ScalingScheduler {

    private static final Logger log = LoggerFactory.getLogger(ScalingScheduler.class);

    private final SmartLbProperties properties;
    private final WebsiteRepository websiteRepository;
    private final ScalingPolicyRepository scalingPolicyRepository;
    private final ScalingOrchestrationService scalingOrchestrationService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.smartlb.smartlb_ai.service.region.DistributedCoordinationService distributedCoordinationService;

    public void setDistributedCoordinationService(com.smartlb.smartlb_ai.service.region.DistributedCoordinationService distributedCoordinationService) {
        this.distributedCoordinationService = distributedCoordinationService;
    }

    public ScalingScheduler(
        SmartLbProperties properties,
        WebsiteRepository websiteRepository,
        ScalingPolicyRepository scalingPolicyRepository,
        ScalingOrchestrationService scalingOrchestrationService
    ) {
        this.properties = properties;
        this.websiteRepository = websiteRepository;
        this.scalingPolicyRepository = scalingPolicyRepository;
        this.scalingOrchestrationService = scalingOrchestrationService;
    }

    @Scheduled(fixedDelayString = "${smartlb.scaling.evaluation-interval-ms:15000}")
    public void runScalingEvaluationCycle() {
        if (!properties.getScaling().isEnabled()) {
            return;
        }

        if (distributedCoordinationService != null) {
            String podId = "pod-" + System.getenv().getOrDefault("HOSTNAME", "local");
            distributedCoordinationService.executeRunnableWithLock(
                "AUTOSCALING_EVALUATION_CYCLE",
                podId,
                java.time.Duration.ofSeconds(12),
                this::doRunScalingEvaluationCycle
            );
        } else {
            doRunScalingEvaluationCycle();
        }
    }

    public void doRunScalingEvaluationCycle() {
        try {
            List<Website> activeWebsites = websiteRepository.findAll().stream()
                .filter(w -> w.getStatus() == WebsiteStatus.ACTIVE)
                .toList();

            for (Website website : activeWebsites) {
                boolean hasPolicy = scalingPolicyRepository.existsByWebsiteId(website.getId());
                if (hasPolicy) {
                    try {
                        scalingOrchestrationService.evaluateAndScale(website.getId());
                    } catch (Exception e) {
                        log.error("Error evaluating scaling for websiteId={}: {}", website.getId(), e.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            log.error("Unexpected error during scaling evaluation cycle: {}", e.getMessage(), e);
        }
    }
}
