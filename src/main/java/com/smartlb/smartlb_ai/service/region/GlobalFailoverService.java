package com.smartlb.smartlb_ai.service.region;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class GlobalFailoverService {

    private final DeploymentRegionRepository regionRepository;
    private final FailoverEventRepository failoverEventRepository;
    private final GlobalRoutingConfigurationRepository routingConfigRepository;
    private final DistributedCoordinationService coordinationService;
    private final SmartLbProperties properties;

    /**
     * Evaluates whether an automated regional failover should be initiated for a degraded or unavailable region.
     */
    @Transactional
    public Optional<FailoverEventResponse> evaluateAndInitiateFailover(
        String failedRegionId,
        FailoverTrigger trigger,
        String reason,
        String evidenceJson
    ) {
        String lockKey = "GTM_FAILOVER:" + failedRegionId;
        String instanceId = "smartlb-node-" + properties.getRegion().getCurrentRegionId();

        // 1. Acquire distributed lock to prevent duplicate concurrent failover triggers
        if (!coordinationService.tryAcquireLock(lockKey, instanceId, Duration.ofSeconds(30))) {
            log.info("Failover evaluation for region {} is already being handled by another cluster node.", failedRegionId);
            return Optional.empty();
        }

        try {
            DeploymentRegion source = regionRepository.findByRegionId(failedRegionId)
                .orElseThrow(() -> new ResourceNotFoundException("Source region not found: " + failedRegionId));

            // 2. Cooldown check: prevent rapid failover loops
            int cooldownSeconds = properties.getRegion().getFailoverCooldownSeconds();
            Instant cooldownWindow = Instant.now().minus(Duration.ofSeconds(cooldownSeconds));
            Optional<FailoverEvent> recentFailover = failoverEventRepository
                .findFirstBySourceRegionIdAndStatusInOrderByDetectedAtDesc(
                    failedRegionId,
                    List.of(FailoverStatus.INITIATED, FailoverStatus.IN_PROGRESS, FailoverStatus.SUCCEEDED)
                );

            if (recentFailover.isPresent() && recentFailover.get().getDetectedAt().isAfter(cooldownWindow)) {
                log.warn("Failover for region {} suppressed: still within cooldown window ({}s).", failedRegionId, cooldownSeconds);
                return Optional.empty();
            }

            // 3. Candidate destination region selection
            List<DeploymentRegion> candidates = regionRepository.findByEnabledTrue().stream()
                .filter(r -> !r.getRegionId().equals(failedRegionId))
                .filter(r -> r.getStatus() == RegionStatus.ACTIVE)
                .sorted(Comparator.comparingInt(DeploymentRegion::getPriority)
                    .thenComparing(r -> r.getMaxRpsCapacity() - r.getCurrentRps(), Comparator.reverseOrder()))
                .toList();

            if (candidates.isEmpty()) {
                log.error("CRITICAL: Cannot fail over from region {}: No eligible ACTIVE destination regions available!", failedRegionId);
                FailoverEvent failedAttempt = FailoverEvent.builder()
                    .sourceRegionId(failedRegionId)
                    .destinationRegionId("NONE_AVAILABLE")
                    .triggerType(trigger)
                    .status(FailoverStatus.FAILED)
                    .reason("No eligible destination region with available capacity")
                    .initiatedBy("AutomatedGtmEngine")
                    .evidenceJson(evidenceJson)
                    .detectedAt(Instant.now())
                    .completedAt(Instant.now())
                    .build();
                failoverEventRepository.save(failedAttempt);
                return Optional.of(FailoverEventResponse.fromEntity(failedAttempt));
            }

            DeploymentRegion destination = candidates.get(0);

            // 4. Record and initiate failover workflow
            Instant now = Instant.now();
            FailoverEvent event = FailoverEvent.builder()
                .sourceRegionId(failedRegionId)
                .destinationRegionId(destination.getRegionId())
                .triggerType(trigger)
                .status(FailoverStatus.INITIATED)
                .reason(reason)
                .initiatedBy("AutomatedGtmEngine")
                .evidenceJson(evidenceJson)
                .detectedAt(now)
                .build();

            event.setStatus(FailoverStatus.SUCCEEDED);
            event.setCompletedAt(Instant.now());
            FailoverEvent saved = failoverEventRepository.save(event);

            // 5. Update global routing primary pointer if configured
            routingConfigRepository.findFirstByWebsiteIdIsNull().ifPresent(config -> {
                if (config.getPrimaryRegionId().equals(failedRegionId)) {
                    config.setPrimaryRegionId(destination.getRegionId());
                    routingConfigRepository.save(config);
                    log.info("Global routing default primary updated from {} to {}", failedRegionId, destination.getRegionId());
                }
            });

            log.warn("REGIONAL FAILOVER EXECUTED: Region {} -> Region {} (reason: {})",
                failedRegionId, destination.getRegionId(), reason);

            return Optional.of(FailoverEventResponse.fromEntity(saved));

        } finally {
            coordinationService.releaseLock(lockKey, instanceId);
        }
    }

    @Transactional
    public FailoverEventResponse reverseFailover(Long failoverId, String initiatedBy) {
        FailoverEvent event = failoverEventRepository.findById(failoverId)
            .orElseThrow(() -> new ResourceNotFoundException("Failover event not found with id: " + failoverId));

        if (event.getStatus() != FailoverStatus.SUCCEEDED) {
            throw new IllegalStateException("Only SUCCEEDED failovers can be reversed. Current status: " + event.getStatus());
        }

        // Verify that original source region is now healthy
        DeploymentRegion originalSource = regionRepository.findByRegionId(event.getSourceRegionId())
            .orElseThrow(() -> new ResourceNotFoundException("Original source region not found: " + event.getSourceRegionId()));

        if (originalSource.getStatus() != RegionStatus.ACTIVE) {
            throw new IllegalStateException("Cannot reverse failover: Original region " + originalSource.getRegionId() +
                " is currently in status " + originalSource.getStatus());
        }

        event.setStatus(FailoverStatus.REVERSED);
        event.setCompletedAt(Instant.now());
        FailoverEvent saved = failoverEventRepository.save(event);

        // Revert global default primary back to original region
        routingConfigRepository.findFirstByWebsiteIdIsNull().ifPresent(config -> {
            if (config.getPrimaryRegionId().equals(event.getDestinationRegionId())) {
                config.setPrimaryRegionId(event.getSourceRegionId());
                routingConfigRepository.save(config);
            }
        });

        log.info("FAILOVER REVERSED: Traffic returned from {} back to {} by {}",
            event.getDestinationRegionId(), event.getSourceRegionId(), initiatedBy);

        return FailoverEventResponse.fromEntity(saved);
    }

    public Page<FailoverEventResponse> getFailoverHistory(Pageable pageable) {
        return failoverEventRepository.findAllByOrderByDetectedAtDesc(pageable)
            .map(FailoverEventResponse::fromEntity);
    }

    public Page<FailoverEventResponse> getTenantFailoverHistory(Long tenantId, Pageable pageable) {
        return failoverEventRepository.findByTenantIdOrderByDetectedAtDesc(tenantId, pageable)
            .map(FailoverEventResponse::fromEntity);
    }
}

