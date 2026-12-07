package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.analytics.AdminPlatformOverviewResponse;
import com.smartlb.smartlb_ai.dto.analytics.AdminTenantSummaryResponse;
import com.smartlb.smartlb_ai.service.analytics.AdminAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST controller for platform administrators to monitor platform-wide operational health.
 */
@RestController
@RequestMapping("/api/v1/admin/analytics")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminAnalyticsController {

    private final AdminAnalyticsService adminAnalyticsService;

    @GetMapping("/overview")
    public ResponseEntity<AdminPlatformOverviewResponse> getOverview() {
        return ResponseEntity.ok(adminAnalyticsService.getPlatformOverview());
    }

    @GetMapping("/tenants")
    public ResponseEntity<List<AdminTenantSummaryResponse>> getTenants() {
        return ResponseEntity.ok(adminAnalyticsService.getTenantSummaries());
    }
}

