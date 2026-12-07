package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.telemetry.TelemetryDatasetPoint;
import com.smartlb.smartlb_ai.service.telemetry.TelemetryDatasetService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controller exposing historical telemetry datasets for ML pipeline extraction and evaluation.
 */
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/websites/{websiteId}/telemetry")
public class TelemetryDatasetController {

    private final TelemetryDatasetService telemetryDatasetService;

    public TelemetryDatasetController(TelemetryDatasetService telemetryDatasetService) {
        this.telemetryDatasetService = telemetryDatasetService;
    }

    @GetMapping("/dataset")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<TelemetryDatasetPoint>> getWebsiteDataset(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @RequestParam(required = false, defaultValue = "60") Integer minutesBack
    ) {
        List<TelemetryDatasetPoint> dataset =
            telemetryDatasetService.getWebsiteDataset(tenantId, websiteId, minutesBack);
        return ResponseEntity.ok(dataset);
    }
}
