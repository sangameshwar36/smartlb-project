package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.monitoring.BackendServerMonitoringResponse;
import com.smartlb.smartlb_ai.dto.monitoring.HealthEventResponse;
import com.smartlb.smartlb_ai.dto.monitoring.MonitoringOverviewResponse;
import com.smartlb.smartlb_ai.dto.monitoring.TimeseriesDataPoint;
import com.smartlb.smartlb_ai.service.telemetry.MonitoringService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Tenant-scoped Monitoring and Observability REST Controller.
 * Provides actual real-time and historical measurements.
 */
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/monitoring")
public class MonitoringController {

    private final MonitoringService monitoringService;

    public MonitoringController(MonitoringService monitoringService) {
        this.monitoringService = monitoringService;
    }

    @GetMapping("/overview")
    public ResponseEntity<MonitoringOverviewResponse> getOverview(
        @PathVariable Long tenantId,
        @RequestParam(required = false, defaultValue = "60") Integer minutesBack
    ) {
        return ResponseEntity.ok(monitoringService.getTenantOverview(tenantId, minutesBack));
    }

    @GetMapping("/timeseries")
    public ResponseEntity<List<TimeseriesDataPoint>> getTimeseries(
        @PathVariable Long tenantId,
        @RequestParam(required = false) Long websiteId,
        @RequestParam(required = false, defaultValue = "60") Integer minutesBack
    ) {
        return ResponseEntity.ok(monitoringService.getTimeseries(tenantId, websiteId, minutesBack));
    }

    @GetMapping("/websites/{websiteId}/servers")
    public ResponseEntity<List<BackendServerMonitoringResponse>> getBackendMonitoring(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @RequestParam(required = false, defaultValue = "60") Integer minutesBack
    ) {
        return ResponseEntity.ok(monitoringService.getWebsiteBackendMonitoring(tenantId, websiteId, minutesBack));
    }

    @GetMapping("/health-events")
    public ResponseEntity<List<HealthEventResponse>> getHealthEvents(
        @PathVariable Long tenantId,
        @RequestParam(required = false, defaultValue = "20") Integer limit
    ) {
        return ResponseEntity.ok(monitoringService.getHealthEvents(tenantId, limit != null ? limit : 20));
    }
}
