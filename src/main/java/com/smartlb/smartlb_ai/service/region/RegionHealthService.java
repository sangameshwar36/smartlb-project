package com.smartlb.smartlb_ai.service.region;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.region.RegionHealthSummaryResponse;
import com.smartlb.smartlb_ai.entity.DeploymentRegion;
import com.smartlb.smartlb_ai.enums.FailoverTrigger;
import com.smartlb.smartlb_ai.enums.RegionStatus;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.DeploymentRegionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class RegionHealthService {

    private final DeploymentRegionRepository regionRepository;
    private final GlobalFailoverService globalFailoverService;
    private final DistributedCoordinationService coordinationService;
    private final SmartLbProperties properties;

    @Scheduled(fixedDelayString = "${smartlb.region.health-check.interval-ms:30000}")
    public void runScheduledHealthCheckCycle() {
        if (!properties.getRegion().isMultiRegionEnabled()) {
            return;
        }

        String instanceId = "health-monitor-" + properties.getRegion().getCurrentRegionId();
        // Leader election: only one cluster instance runs the health check loop at a time
        if (!coordinationService.tryAcquireLock("REGION_HEALTH_MONITOR", instanceId, Duration.ofSeconds(25))) {
            return;
        }

        try {
            evaluateAllRegionsHealth();
        } catch (Exception e) {
            log.error("Error in scheduled region health check cycle: {}", e.getMessage(), e);
        } finally {
            coordinationService.releaseLock("REGION_HEALTH_MONITOR", instanceId);
        }
    }

    @Transactional
    public void evaluateAllRegionsHealth() {
        List<DeploymentRegion> regions = regionRepository.findByEnabledTrue();
        for (DeploymentRegion region : regions) {
            try {
                evaluateRegionHealth(region);
            } catch (Exception e) {
                log.error("Failed to evaluate health for region {}: {}", region.getRegionId(), e.getMessage());
            }
        }
    }

    @Transactional
    public void evaluateRegionHealth(DeploymentRegion region) {
        if (region.getStatus() == RegionStatus.MAINTENANCE || region.getStatus() == RegionStatus.DISABLED) {
            return;
        }

        Instant now = Instant.now();
        region.setLastHealthCheckTime(now);

        boolean probeSuccess = simulateOrProbeRegion(region);

        if (probeSuccess) {
            region.setConsecutiveHealthFailures(0);
            if (region.getAvgLatencyMs() > 250.0 || region.getErrorRatePct() > 5.0) {
                region.setStatus(RegionStatus.DEGRADED);
            } else {
                region.setStatus(RegionStatus.ACTIVE);
            }
        } else {
            int failures = region.getConsecutiveHealthFailures() + 1;
            region.setConsecutiveHealthFailures(failures);
            int threshold = properties.getRegion().getFailoverThreshold();

            if (failures >= threshold && region.getStatus() != RegionStatus.UNAVAILABLE) {
                region.setStatus(RegionStatus.UNAVAILABLE);
                log.warn("Region {} exceeded failure threshold ({}/{}). Transitioned to UNAVAILABLE.",
                    region.getRegionId(), failures, threshold);

                // Trigger automated failover
                globalFailoverService.evaluateAndInitiateFailover(
                    region.getRegionId(),
                    FailoverTrigger.HEALTH_CHECK_FAILURE,
                    "Health probe failure threshold reached (" + failures + "/" + threshold + ")",
                    "{\"consecutiveFailures\":" + failures + ",\"threshold\":" + threshold + "}"
                );
            } else if (failures > 0 && region.getStatus() == RegionStatus.ACTIVE) {
                region.setStatus(RegionStatus.DEGRADED);
            }
        }

        regionRepository.save(region);
    }

    private boolean simulateOrProbeRegion(DeploymentRegion region) {
        // Local region is always healthy if our process is actively evaluating this code
        if (region.getRegionId().equals(properties.getRegion().getCurrentRegionId())) {
            return true;
        }
        // For external/sibling regions in standard test/simulation environments, verify that errorRate < 50%
        return region.getErrorRatePct() < 50.0;
    }

    public RegionHealthSummaryResponse getRegionHealthSummary(Long regionId) {
        DeploymentRegion region = regionRepository.findById(regionId)
            .orElseThrow(() -> new ResourceNotFoundException("Region not found with id: " + regionId));

        return RegionHealthSummaryResponse.builder()
            .regionId(region.getRegionId())
            .name(region.getName())
            .status(region.getStatus())
            .avgLatencyMs(region.getAvgLatencyMs())
            .errorRatePct(region.getErrorRatePct())
            .consecutiveFailures(region.getConsecutiveHealthFailures())
            .lastChecked(region.getLastHealthCheckTime())
            .dependencyHealth(region.getStatus() == RegionStatus.ACTIVE)
            .healthDetails("Region operational status: " + region.getStatus())
            .build();
    }
}

