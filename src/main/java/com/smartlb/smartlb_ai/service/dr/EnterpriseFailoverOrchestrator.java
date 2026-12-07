package com.smartlb.smartlb_ai.service.dr;

import com.smartlb.smartlb_ai.dto.dr.FailoverExecutionRequest;
import com.smartlb.smartlb_ai.dto.gtm.FailoverEventResponse;
import com.smartlb.smartlb_ai.entity.DeploymentRegion;
import com.smartlb.smartlb_ai.entity.FailoverEvent;
import com.smartlb.smartlb_ai.entity.GlobalRoutingConfiguration;
import com.smartlb.smartlb_ai.enums.FailoverStatus;
import com.smartlb.smartlb_ai.enums.FailoverTrigger;
import com.smartlb.smartlb_ai.enums.RegionStatus;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.DeploymentRegionRepository;
import com.smartlb.smartlb_ai.repository.FailoverEventRepository;
import com.smartlb.smartlb_ai.repository.GlobalRoutingConfigurationRepository;
import com.smartlb.smartlb_ai.service.region.DistributedCoordinationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class EnterpriseFailoverOrchestrator {

    private final DeploymentRegionRepository regionRepository;
    private final FailoverEventRepository failoverEventRepository;
    private final GlobalRoutingConfigurationRepository routingConfigRepository;
    private final DistributedCoordinationService coordinationService;

    private static final Duration FAILOVER_COOLDOWN = Duration.ofMinutes(5);

    /**
     * Executes a controlled failover from source to destination region.
     */
    @Transactional
    public FailoverEventResponse executeOrchestratedFailover(FailoverExecutionRequest request, String operator) {
        String sourceId = request.sourceRegionId().strip();
        String targetId = request.targetRegionId().strip();

        if (sourceId.equalsIgnoreCase(targetId)) {
            throw new IllegalArgumentException("Source and target failover regions cannot be identical: " + sourceId);
        }

        DeploymentRegion source = regionRepository.findByRegionId(sourceId)
            .orElseThrow(() -> new ResourceNotFoundException("Source region not found: " + sourceId));

        DeploymentRegion target = regionRepository.findByRegionId(targetId)
            .orElseThrow(() -> new ResourceNotFoundException("Target region not found: " + targetId));

        if (target.getStatus() != RegionStatus.ACTIVE && !Boolean.TRUE.equals(request.forceEmergencyFailover())) {
            throw new IllegalStateException("Target region " + targetId + " is not ACTIVE (current status: " + target.getStatus() + "). Failover aborted.");
        }

        // Anti-oscillation / flapping check
        Optional<FailoverEvent> recentEvent = failoverEventRepository.findFirstBySourceRegionIdOrderByDetectedAtDesc(sourceId);
        if (recentEvent.isPresent()) {
            Duration elapsed = Duration.between(recentEvent.get().getDetectedAt(), Instant.now());
            if (elapsed.compareTo(FAILOVER_COOLDOWN) < 0 && !Boolean.TRUE.equals(request.forceEmergencyFailover())) {
                throw new IllegalStateException("Anti-flapping policy: Region " + sourceId + " underwent failover " +
                    elapsed.toSeconds() + "s ago. Minimum cooldown is " + FAILOVER_COOLDOWN.toSeconds() + "s.");
            }
        }

        // Exclusive distributed lock to prevent concurrent execution
        String lockKey = "ORCHESTRATED_FAILOVER:" + sourceId;
        boolean locked = coordinationService.tryAcquireLock(lockKey, "operator-" + operator, Duration.ofMinutes(2));
        if (!locked) {
            throw new IllegalStateException("Failover operation for region " + sourceId + " is already in progress.");
        }

        try {
            Instant now = Instant.now();
            FailoverEvent event = FailoverEvent.builder()
                .sourceRegionId(sourceId)
                .destinationRegionId(targetId)
                .triggerType(FailoverTrigger.MANUAL_OVERRIDE)
                .status(FailoverStatus.SUCCEEDED)
                .reason(request.reason() != null ? request.reason() : "Operator initiated failover to " + targetId)
                .initiatedBy(operator != null ? operator : "SYSTEM_OPERATOR")
                .detectedAt(now)
                .completedAt(now)
                .build();

            FailoverEvent saved = failoverEventRepository.save(event);

            // Re-point primary region in global routing configuration
            routingConfigRepository.findFirstByWebsiteIdIsNull().ifPresent(config -> {
                config.setPrimaryRegionId(targetId);
                routingConfigRepository.save(config);
            });

            // Adjust priorities on regions (1 = primary, 2 = secondary)
            source.setPriority(2);
            target.setPriority(1);
            regionRepository.save(source);
            regionRepository.save(target);

            log.warn("ENTERPRISE FAILOVER ORCHESTRATED: {} -> {} by {} (reason: {})",
                sourceId, targetId, operator, request.reason());

            return FailoverEventResponse.fromEntity(saved);
        } finally {
            coordinationService.releaseLock(lockKey, "operator-" + operator);
        }
    }

    @Transactional(readOnly = true)
    public List<FailoverEventResponse> getRecentFailovers() {
        return failoverEventRepository.findAllByOrderByDetectedAtDesc(org.springframework.data.domain.PageRequest.of(0, 20))
            .getContent()
            .stream()
            .map(FailoverEventResponse::fromEntity)
            .toList();
    }
}
