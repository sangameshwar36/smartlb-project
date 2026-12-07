package com.smartlb.smartlb_ai.service.region;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.region.CreateRegionRequest;
import com.smartlb.smartlb_ai.dto.region.RegionCapacityResponse;
import com.smartlb.smartlb_ai.dto.region.RegionResponse;
import com.smartlb.smartlb_ai.dto.region.UpdateRegionRequest;
import com.smartlb.smartlb_ai.entity.DeploymentRegion;
import com.smartlb.smartlb_ai.enums.RegionStatus;
import com.smartlb.smartlb_ai.exception.ConflictException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.DeploymentRegionRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class RegionManagementService {

    private final DeploymentRegionRepository regionRepository;
    private final SmartLbProperties properties;

    @PostConstruct
    @Transactional
    public void seedDefaultRegionsIfEmpty() {
        if (regionRepository.count() > 0) {
            return;
        }

        log.info("No deployment regions detected. Bootstrapping default global topologies...");

        DeploymentRegion usEast = DeploymentRegion.builder()
            .regionId("us-east-1")
            .name("US East (N. Virginia)")
            .geographicLocation("North America")
            .publicEntryPoint("https://us-east.smartlb.net")
            .managementEndpoint("http://localhost:8080")
            .status(RegionStatus.ACTIVE)
            .priority(1)
            .weight(50)
            .maxRpsCapacity(10000.0)
            .currentRps(125.0)
            .activeConnections(45)
            .avgLatencyMs(18.5)
            .errorRatePct(0.05)
            .enabled(true)
            .build();

        DeploymentRegion euCentral = DeploymentRegion.builder()
            .regionId("eu-central-1")
            .name("EU Central (Frankfurt)")
            .geographicLocation("Europe")
            .publicEntryPoint("https://eu-central.smartlb.net")
            .managementEndpoint("http://backend-eu:8080")
            .status(RegionStatus.ACTIVE)
            .priority(2)
            .weight(30)
            .maxRpsCapacity(8000.0)
            .currentRps(80.0)
            .activeConnections(25)
            .avgLatencyMs(24.2)
            .errorRatePct(0.08)
            .enabled(true)
            .build();

        DeploymentRegion apSouth = DeploymentRegion.builder()
            .regionId("ap-south-1")
            .name("Asia Pacific (Mumbai)")
            .geographicLocation("Asia")
            .publicEntryPoint("https://ap-south.smartlb.net")
            .managementEndpoint("http://backend-ap:8080")
            .status(RegionStatus.ACTIVE)
            .priority(3)
            .weight(20)
            .maxRpsCapacity(6000.0)
            .currentRps(45.0)
            .activeConnections(15)
            .avgLatencyMs(32.1)
            .errorRatePct(0.12)
            .enabled(true)
            .build();

        regionRepository.saveAll(List.of(usEast, euCentral, apSouth));
        log.info("Default multi-region topology seeded successfully (us-east-1, eu-central-1, ap-south-1).");
    }

    public List<RegionResponse> listRegions() {
        return regionRepository.findAll().stream()
            .map(RegionResponse::fromEntity)
            .toList();
    }

    public List<RegionResponse> listActiveRegions() {
        return regionRepository.findByStatusAndEnabledTrue(RegionStatus.ACTIVE).stream()
            .map(RegionResponse::fromEntity)
            .toList();
    }

    public RegionResponse getRegionById(Long id) {
        DeploymentRegion region = regionRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Deployment region not found with id: " + id));
        return RegionResponse.fromEntity(region);
    }

    public DeploymentRegion getEntityByRegionId(String regionId) {
        return regionRepository.findByRegionId(regionId)
            .orElseThrow(() -> new ResourceNotFoundException("Deployment region not found: " + regionId));
    }

    @Transactional
    public RegionResponse createRegion(CreateRegionRequest req) {
        if (regionRepository.existsByRegionId(req.getRegionId())) {
            throw new ConflictException("Region with identifier already exists: " + req.getRegionId());
        }

        DeploymentRegion region = DeploymentRegion.builder()
            .regionId(req.getRegionId())
            .name(req.getName())
            .geographicLocation(req.getGeographicLocation())
            .publicEntryPoint(req.getPublicEntryPoint())
            .managementEndpoint(req.getManagementEndpoint())
            .priority(req.getPriority() != null ? req.getPriority() : 1)
            .weight(req.getWeight() != null ? req.getWeight() : 50)
            .maxRpsCapacity(req.getMaxRpsCapacity() != null ? req.getMaxRpsCapacity() : 5000.0)
            .status(RegionStatus.ACTIVE)
            .enabled(true)
            .build();

        DeploymentRegion saved = regionRepository.save(region);
        log.info("Created new platform deployment region: id={} regionId={}", saved.getId(), saved.getRegionId());
        return RegionResponse.fromEntity(saved);
    }

    @Transactional
    public RegionResponse updateRegion(Long id, UpdateRegionRequest req) {
        DeploymentRegion region = regionRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Deployment region not found with id: " + id));

        if (req.getName() != null) region.setName(req.getName());
        if (req.getGeographicLocation() != null) region.setGeographicLocation(req.getGeographicLocation());
        if (req.getPublicEntryPoint() != null) region.setPublicEntryPoint(req.getPublicEntryPoint());
        if (req.getManagementEndpoint() != null) region.setManagementEndpoint(req.getManagementEndpoint());
        if (req.getStatus() != null) region.setStatus(req.getStatus());
        if (req.getPriority() != null) region.setPriority(req.getPriority());
        if (req.getWeight() != null) region.setWeight(req.getWeight());
        if (req.getMaxRpsCapacity() != null) region.setMaxRpsCapacity(req.getMaxRpsCapacity());
        if (req.getEnabled() != null) region.setEnabled(req.getEnabled());

        DeploymentRegion saved = regionRepository.save(region);
        log.info("Updated deployment region id={} regionId={}", saved.getId(), saved.getRegionId());
        return RegionResponse.fromEntity(saved);
    }

    @Transactional
    public void deleteRegion(Long id) {
        DeploymentRegion region = regionRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Deployment region not found with id: " + id));
        regionRepository.delete(region);
        log.warn("Deleted deployment region: id={} regionId={}", id, region.getRegionId());
    }

    @Transactional
    public RegionResponse setMaintenanceMode(Long id, boolean maintenance) {
        DeploymentRegion region = regionRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Deployment region not found with id: " + id));

        region.setStatus(maintenance ? RegionStatus.MAINTENANCE : RegionStatus.ACTIVE);
        DeploymentRegion saved = regionRepository.save(region);
        log.info("Toggled maintenance mode for region {}: status={}", saved.getRegionId(), saved.getStatus());
        return RegionResponse.fromEntity(saved);
    }

    public RegionCapacityResponse getRegionCapacity(Long id) {
        DeploymentRegion region = regionRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Deployment region not found with id: " + id));

        double availableRps = Math.max(0.0, region.getMaxRpsCapacity() - region.getCurrentRps());
        double utilizationPct = region.getMaxRpsCapacity() > 0
            ? (region.getCurrentRps() / region.getMaxRpsCapacity()) * 100.0
            : 0.0;
        boolean canAcceptTraffic = region.getStatus() == RegionStatus.ACTIVE && availableRps > 50.0;

        return RegionCapacityResponse.builder()
            .regionId(region.getRegionId())
            .name(region.getName())
            .maxRpsCapacity(region.getMaxRpsCapacity())
            .currentRps(region.getCurrentRps())
            .availableRps(availableRps)
            .capacityUtilizationPct(utilizationPct)
            .activeConnections(region.getActiveConnections())
            .activeReplicas(2)
            .canAcceptTraffic(canAcceptTraffic)
            .build();
    }
}
