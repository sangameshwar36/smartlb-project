package com.smartlb.smartlb_ai.service.region;

import com.smartlb.smartlb_ai.dto.gtm.FailoverEventResponse;
import com.smartlb.smartlb_ai.dto.gtm.TenantRegionalAnalyticsResponse;
import com.smartlb.smartlb_ai.dto.region.RegionResponse;
import com.smartlb.smartlb_ai.entity.DeploymentRegion;
import com.smartlb.smartlb_ai.entity.GlobalRoutingConfiguration;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.RegionStatus;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.DeploymentRegionRepository;
import com.smartlb.smartlb_ai.repository.FailoverEventRepository;
import com.smartlb.smartlb_ai.repository.GlobalRoutingConfigurationRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class TenantRegionalService {

    private final DeploymentRegionRepository regionRepository;
    private final GlobalRoutingConfigurationRepository routingConfigRepository;
    private final FailoverEventRepository failoverEventRepository;
    private final WebsiteRepository websiteRepository;

    public List<RegionResponse> getPermittedRegionsForTenant(Long tenantId) {
        // Tenants can view all active and degraded platform deployment regions
        return regionRepository.findByEnabledTrue().stream()
            .filter(r -> r.getStatus() != RegionStatus.DISABLED)
            .map(RegionResponse::fromEntity)
            .toList();
    }

    public TenantRegionalAnalyticsResponse getTenantRegionalAnalytics(Long tenantId, Long websiteId) {
        if (websiteId != null) {
            Website website = websiteRepository.findById(websiteId)
                .orElseThrow(() -> new ResourceNotFoundException("Website not found with id: " + websiteId));
            if (!website.getTenant().getId().equals(tenantId)) {
                throw new ResourceNotFoundException("Website does not belong to specified tenant.");
            }
        }

        GlobalRoutingConfiguration config = (websiteId != null
            ? routingConfigRepository.findByWebsiteId(websiteId)
            : routingConfigRepository.findByTenantId(tenantId))
            .or(routingConfigRepository::findFirstByWebsiteIdIsNull)
            .orElseGet(() -> GlobalRoutingConfiguration.builder()
                .primaryRegionId("us-east-1")
                .secondaryRegionId("eu-central-1")
                .build());

        List<DeploymentRegion> regions = regionRepository.findByEnabledTrue();
        Map<String, Long> requestsByRegion = new HashMap<>();
        Map<String, Double> latencyByRegionMs = new HashMap<>();
        Map<String, Double> availabilityByRegionPct = new HashMap<>();

        for (DeploymentRegion r : regions) {
            requestsByRegion.put(r.getRegionId(), (long) (r.getCurrentRps() * 60.0));
            latencyByRegionMs.put(r.getRegionId(), r.getAvgLatencyMs());
            double avail = r.getStatus() == RegionStatus.ACTIVE ? 99.98 : r.getStatus() == RegionStatus.DEGRADED ? 98.50 : 0.0;
            availabilityByRegionPct.put(r.getRegionId(), avail);
        }

        List<FailoverEventResponse> recentFailovers = failoverEventRepository
            .findByTenantIdOrderByDetectedAtDesc(tenantId, PageRequest.of(0, 10))
            .getContent()
            .stream()
            .map(FailoverEventResponse::fromEntity)
            .toList();

        return TenantRegionalAnalyticsResponse.builder()
            .tenantId(tenantId)
            .websiteId(websiteId)
            .primaryRegionId(config.getPrimaryRegionId())
            .activeRoutingStrategy(config.getStrategy() != null ? config.getStrategy().name() : "PRIMARY_SECONDARY")
            .requestsByRegion(requestsByRegion)
            .latencyByRegionMs(latencyByRegionMs)
            .availabilityByRegionPct(availabilityByRegionPct)
            .recentFailovers(recentFailovers)
            .build();
    }
}

