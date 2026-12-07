package com.smartlb.smartlb_ai.service.capacity;

import com.smartlb.smartlb_ai.dto.capacity.CapacityForecastResponse;
import com.smartlb.smartlb_ai.dto.capacity.SimulationRequest;
import com.smartlb.smartlb_ai.dto.capacity.SimulationResultResponse;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.enums.ForecastHorizon;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.OverloadRisk;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.capacity.provider.CloudProviderAdapter;
import com.smartlb.smartlb_ai.service.capacity.provider.CloudProviderFactory;
import com.smartlb.smartlb_ai.service.state.BackendRuntimeState;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Capacity Simulation and What-If analysis engine.
 * Allows administrators and SREs to model infrastructure resilience, regional failovers,
 * traffic surges, and multi-cloud migrations in-memory without mutating live environments.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CapacitySimulationEngine {

    private final CapacityPlanningEngine capacityPlanningEngine;
    private final WebsiteRepository websiteRepository;
    private final BackendServerRepository backendServerRepository;
    private final BackendStateTracker backendStateTracker;
    private final CloudProviderFactory cloudProviderFactory;

    /**
     * Executes a What-If capacity and cost simulation.
     */
    public SimulationResultResponse runSimulation(SimulationRequest request) {
        if (request == null || request.scenarioType() == null) {
            throw new IllegalArgumentException("Simulation scenario type is required");
        }

        Long websiteId = request.websiteId();
        if (websiteId == null) {
            List<Website> websites = request.tenantId() != null
                ? websiteRepository.findByTenantId(request.tenantId())
                : websiteRepository.findAll();
            if (websites.isEmpty()) {
                throw new IllegalStateException("No websites found to simulate scenario");
            }
            websiteId = websites.get(0).getId();
        }

        Website website = websiteRepository.findById(websiteId)
            .orElseThrow(() -> new IllegalArgumentException("Website not found: " + request.websiteId()));

        // Baseline capacity forecast
        CapacityForecastResponse baselineForecast = capacityPlanningEngine.forecastCapacity(websiteId, ForecastHorizon.ONE_HOUR);

        List<BackendServer> backends = backendServerRepository.findByWebsiteId(websiteId);
        int baselineHealthy = 0;
        for (BackendServer b : backends) {
            if (b.isEnabled()) {
                BackendRuntimeState state = backendStateTracker.getOrCreate(b);
                if (state.getHealthStatus() == HealthStatus.HEALTHY) {
                    baselineHealthy++;
                }
            }
        }
        baselineHealthy = Math.max(1, baselineHealthy);

        CloudProvider targetProvider = request.targetCloudProvider() != null ? request.targetCloudProvider() : CloudProvider.SELF_HOSTED;
        CloudProviderAdapter providerAdapter = cloudProviderFactory.getAdapter(targetProvider);
        CloudProviderAdapter baselineAdapter = cloudProviderFactory.getAdapter(CloudProvider.SELF_HOSTED);

        // Calculate baseline monthly cost
        BigDecimal computeHourlyBaseline = baselineAdapter.getComputeHourlyRate("us-east-1", "t3.medium");
        BigDecimal monthlyHours = new BigDecimal("730"); // Average hours in month
        BigDecimal baselineMonthlyCost = computeHourlyBaseline
            .multiply(BigDecimal.valueOf(baselineHealthy))
            .multiply(monthlyHours)
            .setScale(2, RoundingMode.HALF_UP);

        // Simulation parameters
        double safeRps = CapacityPlanningEngine.DEFAULT_SAFE_RPS_PER_REPLICA;
        int projectedInstances = baselineHealthy;
        double projectedDemandRps = baselineForecast.peakDemandRps();
        double projectedCapacityRps = baselineHealthy * safeRps;
        double projectedHeadroomPercent = 0.0;
        OverloadRisk overloadRisk = OverloadRisk.LOW;
        String scalingAction = "No scaling required";
        String reliabilityRisk = "LOW";
        List<String> assumptions = new ArrayList<>();
        double confidence = 0.90;

        switch (request.scenarioType()) {
            case TRAFFIC_GROWTH -> {
                double multiplier = request.trafficMultiplier() != null && request.trafficMultiplier() > 0 ? request.trafficMultiplier() : 1.5;
                projectedDemandRps = baselineForecast.peakDemandRps() * multiplier;
                projectedInstances = Math.max(baselineHealthy, (int) Math.ceil(projectedDemandRps / safeRps));
                projectedCapacityRps = projectedInstances * safeRps;
                projectedHeadroomPercent = ((projectedCapacityRps - projectedDemandRps) / projectedCapacityRps) * 100.0;
                overloadRisk = projectedHeadroomPercent < 10.0 ? OverloadRisk.HIGH : OverloadRisk.LOW;
                scalingAction = "Auto-scaler would scale UP from " + baselineHealthy + " to " + projectedInstances + " replicas";
                reliabilityRisk = projectedInstances > 10 ? "MEDIUM" : "LOW";
                assumptions.add("Traffic surge of " + ((multiplier - 1.0) * 100.0) + "% across peak window");
                assumptions.add("Backend replica capacity holds constant at " + safeRps + " RPS/instance");
            }
            case BACKEND_FAILURE -> {
                int failedCount = request.simulatedFailedBackendsCount() != null && request.simulatedFailedBackendsCount() > 0
                    ? request.simulatedFailedBackendsCount()
                    : 1;
                projectedDemandRps = baselineForecast.peakDemandRps();
                projectedInstances = Math.max(0, baselineHealthy - failedCount);
                projectedCapacityRps = projectedInstances * safeRps;
                if (projectedCapacityRps > 0) {
                    projectedHeadroomPercent = ((projectedCapacityRps - projectedDemandRps) / projectedCapacityRps) * 100.0;
                    overloadRisk = projectedHeadroomPercent < 0 ? OverloadRisk.CRITICAL : (projectedHeadroomPercent < 15 ? OverloadRisk.HIGH : OverloadRisk.MODERATE);
                } else {
                    projectedHeadroomPercent = -100.0;
                    overloadRisk = OverloadRisk.CRITICAL;
                }
                scalingAction = "Circuit breakers isolate " + failedCount + " instances. Self-healing triggered to replace lost nodes.";
                reliabilityRisk = overloadRisk == OverloadRisk.CRITICAL ? "CRITICAL" : "HIGH";
                assumptions.add("Sudden hardware or container crash on " + failedCount + " replica(s)");
                assumptions.add("Remaining instances absorb 100% of incoming active connections");
            }
            case REGIONAL_FAILOVER -> {
                String region = request.simulatedFailedRegion() != null ? request.simulatedFailedRegion() : "us-east-1";
                projectedDemandRps = baselineForecast.peakDemandRps() * 1.0;
                projectedInstances = Math.max(1, baselineHealthy); // Diverted to secondary region
                projectedCapacityRps = projectedInstances * safeRps;
                projectedHeadroomPercent = ((projectedCapacityRps - projectedDemandRps) / projectedCapacityRps) * 100.0;
                overloadRisk = projectedHeadroomPercent < 15.0 ? OverloadRisk.HIGH : OverloadRisk.MODERATE;
                scalingAction = "Global DNS and Anycast redirect 100% of traffic from " + region + " to secondary region eu-central-1";
                reliabilityRisk = "MEDIUM";
                assumptions.add("Complete regional network partition or cloud outage in " + region);
                assumptions.add("Cross-region latency increases by ~80ms during failover period");
            }
            case MIN_REPLICA_CHANGE -> {
                int minReplicas = request.simulatedMinReplicas() != null ? request.simulatedMinReplicas() : (baselineHealthy + 2);
                projectedDemandRps = baselineForecast.peakDemandRps();
                projectedInstances = Math.max(minReplicas, (int) Math.ceil(projectedDemandRps / safeRps));
                projectedCapacityRps = projectedInstances * safeRps;
                projectedHeadroomPercent = ((projectedCapacityRps - projectedDemandRps) / projectedCapacityRps) * 100.0;
                overloadRisk = OverloadRisk.LOW;
                scalingAction = "Scaling policy baseline floor raised to " + minReplicas + " replicas";
                reliabilityRisk = "LOW";
                assumptions.add("Policy update sets minimum warm standby capacity to " + minReplicas);
            }
            case PROVIDER_MIGRATION -> {
                projectedDemandRps = baselineForecast.peakDemandRps();
                projectedInstances = baselineHealthy;
                projectedCapacityRps = projectedInstances * safeRps;
                projectedHeadroomPercent = ((projectedCapacityRps - projectedDemandRps) / projectedCapacityRps) * 100.0;
                overloadRisk = OverloadRisk.LOW;
                scalingAction = "Workload migration to target provider " + targetProvider.name();
                reliabilityRisk = "LOW";
                assumptions.add("Identical compute instance profile provisioned on " + targetProvider.name());
            }
            case MEMORY_PRESSURE_SPIKE -> {
                projectedDemandRps = baselineForecast.peakDemandRps();
                projectedInstances = Math.max(baselineHealthy, (int) Math.ceil(baselineHealthy * 1.3));
                projectedCapacityRps = projectedInstances * safeRps;
                projectedHeadroomPercent = ((projectedCapacityRps - projectedDemandRps) / projectedCapacityRps) * 100.0;
                overloadRisk = OverloadRisk.MODERATE;
                scalingAction = "Memory threshold trigger (>85%) invokes predictive scale-out by 30%";
                reliabilityRisk = "MEDIUM";
                assumptions.add("Memory leak or large payload spike adds 40% RAM pressure per replica");
            }
        }

        projectedHeadroomPercent = Math.round(projectedHeadroomPercent * 10.0) / 10.0;

        // Calculate projected monthly cost on target provider
        BigDecimal computeHourlyProjected = providerAdapter.getComputeHourlyRate("us-east-1", "t3.medium");
        BigDecimal projectedMonthlyCost = computeHourlyProjected
            .multiply(BigDecimal.valueOf(projectedInstances))
            .multiply(monthlyHours)
            .setScale(2, RoundingMode.HALF_UP);

        BigDecimal costDifference = projectedMonthlyCost.subtract(baselineMonthlyCost).setScale(2, RoundingMode.HALF_UP);

        return SimulationResultResponse.builder()
            .scenarioType(request.scenarioType())
            .scenarioDescription("What-If Simulation for " + website.getDomain() + ": " + request.scenarioType().name())
            .baselineInstances(baselineHealthy)
            .projectedInstances(projectedInstances)
            .baselineCapacityRps(baselineHealthy * safeRps)
            .projectedCapacityRps(projectedCapacityRps)
            .projectedDemandRps(projectedDemandRps)
            .projectedHeadroomPercent(projectedHeadroomPercent)
            .overloadRisk(overloadRisk)
            .estimatedMonthlyCostBaseline(baselineMonthlyCost)
            .estimatedMonthlyCostProjected(projectedMonthlyCost)
            .costDifference(costDifference)
            .currency(providerAdapter.getCurrency())
            .expectedScalingActions(scalingAction)
            .reliabilityRisk(reliabilityRisk)
            .assumptions(assumptions)
            .confidence(confidence)
            .build();
    }
}
