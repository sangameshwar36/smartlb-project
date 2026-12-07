package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.DashboardSummaryResponse;
import com.smartlb.smartlb_ai.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for tenant management dashboard configuration summaries.
 */
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/summary")
    public ResponseEntity<DashboardSummaryResponse> getSummary(@PathVariable Long tenantId) {
        return ResponseEntity.ok(dashboardService.getSummary(tenantId));
    }
}
