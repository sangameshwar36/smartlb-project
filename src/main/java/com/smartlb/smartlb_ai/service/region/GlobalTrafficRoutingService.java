package com.smartlb.smartlb_ai.service.region;

import com.smartlb.smartlb_ai.dto.gtm.GlobalRoutingConfigRequest;
import com.smartlb.smartlb_ai.dto.gtm.GlobalRoutingConfigResponse;
import com.smartlb.smartlb_ai.dto.gtm.GlobalRoutingDecisionResponse;
import com.smartlb.smartlb_ai.entity.DeploymentRegion;
import com.smartlb.smartlb_ai.entity.GlobalRoutingConfiguration;
import com.smartlb.smartlb_ai.enums.GlobalRoutingStrategy;
import com.smartlb.smartlb_ai.enums.RegionStatus;
import com.smartlb.smartlb_ai.exception.NoEligibleBackendException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.DeploymentRegionRepository;
import com.smartlb.smartlb_ai.repository.GlobalRoutingConfigurationRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
@Slf4j
public class GlobalTrafficRoutingService {

    private final DeploymentRegionRepository regionRepository;
    private final GlobalRoutingConfigurationRepository routingConfigRepository;

    @PostConstruct
    @Transactional
    public void seedDefaultGlobalRoutingIfEmpty() {
        if (routingConfigRepository.findFirstByWebsiteIdIsNull().isPresent()) {
            return;
        }

        GlobalRoutingConfiguration defaultCfg = GlobalRoutingConfiguration.builder()
            .strategy(GlobalRoutingStrategy.PRIMARY_SECONDARY)
            .primaryRegionId("us-east-1")
            .secondaryRegionId("eu-central-1")
            .failoverThreshold(3)
            .cooldownSeconds(300)
            .build();

        routingConfigRepository.save(defaultCfg);
        log.info("Default global traffic routing configuration seeded (Primary: us-east-1, Secondary: eu-central-1).");
    }

    /**
     * Resolves the target deployment region for incoming traffic according to the configured GTM policy.
     */
    public GlobalRoutingDecisionResponse resolveTargetRegion(Long websiteId, String clientIp) {
        GlobalRoutingConfiguration config = routingConfigRepository.findByWebsiteId(websiteId)
            .or(routingConfigRepository::findFirstByWebsiteIdIsNull)
            .orElseGet(() -> GlobalRoutingConfiguration.builder()
                .strategy(GlobalRoutingStrategy.PRIMARY_SECONDARY)
                .primaryRegionId("us-east-1")
                .secondaryRegionId("eu-central-1")
                .build()
            );

        List<DeploymentRegion> enabledRegions = regionRepository.findByEnabledTrue();
        if (enabledRegions.isEmpty()) {
            throw new NoEligibleBackendException("No enabled SmartLB-AI deployment regions registered in the platform.");
        }

        DeploymentRegion selected;
        String reason;
        boolean isFailover = false;

        switch (config.getStrategy()) {
            case PRIMARY_SECONDARY -> {
                DeploymentRegion primary = regionRepository.findByRegionId(config.getPrimaryRegionId()).orElse(null);
                if (primary != null && primary.isEnabled() && (primary.getStatus() == RegionStatus.ACTIVE || primary.getStatus() == RegionStatus.DEGRADED)) {
                    selected = primary;
                    reason = "Primary region " + primary.getRegionId() + " is operational (" + primary.getStatus() + ")";
                } else {
                    isFailover = true;
                    // Try secondary region
                    DeploymentRegion secondary = config.getSecondaryRegionId() != null
                        ? regionRepository.findByRegionId(config.getSecondaryRegionId()).orElse(null)
                        : null;

                    if (secondary != null && secondary.isEnabled() && secondary.getStatus() == RegionStatus.ACTIVE) {
                        selected = secondary;
                        reason = "Primary region down; routed to designated secondary region " + secondary.getRegionId();
                    } else {
                        // Fallback to highest priority active region
                        selected = enabledRegions.stream()
                            .filter(r -> r.getStatus() == RegionStatus.ACTIVE)
                            .min(Comparator.comparingInt(DeploymentRegion::getPriority))
                            .orElse(enabledRegions.get(0));
                        reason = "Primary and secondary regions unavailable; routed to fallback active region " + selected.getRegionId();
                    }
                }
            }

            case LATENCY_AWARE -> {
                // Route to active region with lowest measured network latency
                selected = enabledRegions.stream()
                    .filter(r -> r.getStatus() == RegionStatus.ACTIVE || r.getStatus() == RegionStatus.DEGRADED)
                    .min(Comparator.comparingDouble(DeploymentRegion::getAvgLatencyMs))
                    .orElse(enabledRegions.get(0));
                reason = "Selected region with lowest measured latency: " + selected.getRegionId() + " (" + selected.getAvgLatencyMs() + "ms)";
            }

            case CAPACITY_AWARE -> {
                // Route to region with highest available RPS capacity headroom
                selected = enabledRegions.stream()
                    .filter(r -> r.getStatus() == RegionStatus.ACTIVE)
                    .max(Comparator.comparingDouble(r -> r.getMaxRpsCapacity() - r.getCurrentRps()))
                    .orElse(enabledRegions.get(0));
                double available = Math.max(0, selected.getMaxRpsCapacity() - selected.getCurrentRps());
                reason = "Selected region with highest available headroom: " + selected.getRegionId() + " (" + (int) available + " RPS free)";
            }

            case WEIGHTED -> {
                List<DeploymentRegion> active = enabledRegions.stream()
                    .filter(r -> r.getStatus() == RegionStatus.ACTIVE)
                    .toList();

                if (active.isEmpty()) {
                    selected = enabledRegions.get(0);
                    reason = "No active regions; routed to default";
                } else {
                    int totalWeight = active.stream().mapToInt(DeploymentRegion::getWeight).sum();
                    if (totalWeight <= 0) totalWeight = 1;
                    int rand = ThreadLocalRandom.current().nextInt(totalWeight);
                    int cumulative = 0;
                    DeploymentRegion picked = active.get(0);
                    for (DeploymentRegion r : active) {
                        cumulative += r.getWeight();
                        if (rand < cumulative) {
                            picked = r;
                            break;
                        }
                    }
                    selected = picked;
                    reason = "Selected via administrative weight (" + selected.getWeight() + "/" + totalWeight + ")";
                }
            }

            case FAILOVER -> {
                // Exclude any UNAVAILABLE region, pick lowest priority number
                selected = enabledRegions.stream()
                    .filter(r -> r.getStatus() == RegionStatus.ACTIVE)
                    .min(Comparator.comparingInt(DeploymentRegion::getPriority))
                    .orElse(enabledRegions.get(0));
                reason = "Failover policy active: routed to " + selected.getRegionId();
                isFailover = true;
            }

            default -> {
                selected = enabledRegions.get(0);
                reason = "Default fallback routing";
            }
        }

        return GlobalRoutingDecisionResponse.builder()
            .selectedRegionId(selected.getRegionId())
            .selectedRegionName(selected.getName())
            .publicEntryPoint(selected.getPublicEntryPoint())
            .strategyApplied(config.getStrategy())
            .decisionReason(reason)
            .isFailoverRoute(isFailover)
            .clientIp(clientIp)
            .measuredLatencyMs(selected.getAvgLatencyMs())
            .decisionTimestamp(Instant.now())
            .build();
    }

    public GlobalRoutingConfigResponse getGlobalRoutingConfig(Long websiteId) {
        GlobalRoutingConfiguration config = (websiteId != null
            ? routingConfigRepository.findByWebsiteId(websiteId)
            : routingConfigRepository.findFirstByWebsiteIdIsNull())
            .orElseThrow(() -> new ResourceNotFoundException("Global routing configuration not found."));
        return GlobalRoutingConfigResponse.fromEntity(config);
    }

    @Transactional
    public GlobalRoutingConfigResponse saveOrUpdateGlobalRoutingConfig(GlobalRoutingConfigRequest req) {
        GlobalRoutingConfiguration config;
        if (req.getWebsiteId() != null) {
            config = routingConfigRepository.findByWebsiteId(req.getWebsiteId())
                .orElse(GlobalRoutingConfiguration.builder().websiteId(req.getWebsiteId()).build());
        } else {
            config = routingConfigRepository.findFirstByWebsiteIdIsNull()
                .orElse(GlobalRoutingConfiguration.builder().build());
        }

        config.setStrategy(req.getStrategy());
        config.setPrimaryRegionId(req.getPrimaryRegionId());
        config.setSecondaryRegionId(req.getSecondaryRegionId());
        if (req.getFailoverThreshold() != null) config.setFailoverThreshold(req.getFailoverThreshold());
        if (req.getCooldownSeconds() != null) config.setCooldownSeconds(req.getCooldownSeconds());
        if (req.getTenantId() != null) config.setTenantId(req.getTenantId());

        GlobalRoutingConfiguration saved = routingConfigRepository.save(config);
        log.info("Saved global routing configuration id={} strategy={}", saved.getId(), saved.getStrategy());
        return GlobalRoutingConfigResponse.fromEntity(saved);
    }
}

