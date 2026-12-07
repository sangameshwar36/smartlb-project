package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.region.CreateRegionRequest;
import com.smartlb.smartlb_ai.dto.region.RegionCapacityResponse;
import com.smartlb.smartlb_ai.dto.region.RegionHealthSummaryResponse;
import com.smartlb.smartlb_ai.dto.region.RegionResponse;
import com.smartlb.smartlb_ai.dto.region.UpdateRegionRequest;
import com.smartlb.smartlb_ai.service.region.RegionHealthService;
import com.smartlb.smartlb_ai.service.region.RegionManagementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/regions")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminRegionController {

    private final RegionManagementService regionManagementService;
    private final RegionHealthService regionHealthService;

    @GetMapping
    public ResponseEntity<List<RegionResponse>> listRegions() {
        return ResponseEntity.ok(regionManagementService.listRegions());
    }

    @PostMapping
    public ResponseEntity<RegionResponse> createRegion(@Valid @RequestBody CreateRegionRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(regionManagementService.createRegion(req));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RegionResponse> getRegion(@PathVariable Long id) {
        return ResponseEntity.ok(regionManagementService.getRegionById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<RegionResponse> updateRegion(
        @PathVariable Long id,
        @Valid @RequestBody UpdateRegionRequest req
    ) {
        return ResponseEntity.ok(regionManagementService.updateRegion(id, req));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteRegion(@PathVariable Long id) {
        regionManagementService.deleteRegion(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/maintenance")
    public ResponseEntity<RegionResponse> toggleMaintenance(
        @PathVariable Long id,
        @RequestParam boolean maintenance
    ) {
        return ResponseEntity.ok(regionManagementService.setMaintenanceMode(id, maintenance));
    }

    @GetMapping("/{id}/capacity")
    public ResponseEntity<RegionCapacityResponse> getCapacity(@PathVariable Long id) {
        return ResponseEntity.ok(regionManagementService.getRegionCapacity(id));
    }

    @GetMapping("/{id}/health")
    public ResponseEntity<RegionHealthSummaryResponse> getHealth(@PathVariable Long id) {
        return ResponseEntity.ok(regionHealthService.getRegionHealthSummary(id));
    }
}

