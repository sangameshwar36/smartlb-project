package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.capacity.CapacityForecastResponse;
import com.smartlb.smartlb_ai.dto.capacity.InfrastructureOverviewResponse;
import com.smartlb.smartlb_ai.dto.capacity.SimulationRequest;
import com.smartlb.smartlb_ai.dto.capacity.SimulationResultResponse;
import com.smartlb.smartlb_ai.entity.InfrastructureResource;
import com.smartlb.smartlb_ai.enums.ForecastHorizon;
import com.smartlb.smartlb_ai.enums.ResourceStatus;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.capacity.CapacityPlanningEngine;
import com.smartlb.smartlb_ai.service.capacity.CapacitySimulationEngine;
import com.smartlb.smartlb_ai.service.capacity.InfrastructureInventoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for infrastructure inventory, capacity planning, and What-If simulations.
 */
@RestController
@RequestMapping("/api/v1/capacity")
@RequiredArgsConstructor
public class CapacityPlanningController {

    private final InfrastructureInventoryService inventoryService;
    private final CapacityPlanningEngine capacityPlanningEngine;
    private final CapacitySimulationEngine simulationEngine;
    private final TenantAccessValidator accessValidator;

    @GetMapping("/inventory/overview")
    public ResponseEntity<InfrastructureOverviewResponse> getInventoryOverview(
        @RequestParam(required = false) Long tenantId
    ) {
        if (tenantId != null) {
            accessValidator.verifyTenantAccess(tenantId);
        }
        return ResponseEntity.ok(inventoryService.getOverview(tenantId));
    }

    @GetMapping("/inventory/resources")
    public ResponseEntity<List<InfrastructureResource>> listResources(
        @RequestParam(required = false) Long tenantId,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) ResourceStatus status
    ) {
        if (tenantId != null) {
            accessValidator.verifyTenantAccess(tenantId);
        }
        return ResponseEntity.ok(inventoryService.listResources(tenantId, region, status));
    }

    @PostMapping("/inventory/sync")
    public ResponseEntity<List<InfrastructureResource>> syncInventory(
        @RequestParam(required = false) Long tenantId
    ) {
        if (tenantId != null) {
            accessValidator.verifyTenantAccess(tenantId);
        }
        return ResponseEntity.ok(inventoryService.syncInventoryWithRuntime(tenantId));
    }

    @GetMapping("/forecast")
    public ResponseEntity<CapacityForecastResponse> getForecast(
        @RequestParam Long websiteId,
        @RequestParam(required = false, defaultValue = "ONE_HOUR") ForecastHorizon horizon
    ) {
        Long resolvedTenantId = accessValidator.resolveTenantId(null);
        accessValidator.verifyAndGetWebsite(resolvedTenantId, websiteId);
        return ResponseEntity.ok(capacityPlanningEngine.forecastCapacity(websiteId, horizon));
    }

    @PostMapping("/simulate")
    public ResponseEntity<SimulationResultResponse> simulate(
        @RequestBody SimulationRequest request
    ) {
        if (request.tenantId() != null) {
            accessValidator.verifyTenantAccess(request.tenantId());
        }
        if (request.websiteId() != null) {
            Long resolvedTenantId = accessValidator.resolveTenantId(request.tenantId());
            accessValidator.verifyAndGetWebsite(resolvedTenantId, request.websiteId());
        }
        return ResponseEntity.ok(simulationEngine.runSimulation(request));
    }
}
