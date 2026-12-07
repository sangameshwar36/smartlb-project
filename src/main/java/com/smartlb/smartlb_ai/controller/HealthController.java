package com.smartlb.smartlb_ai.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

/**
 * Lightweight application health endpoint.
 *
 * <p>Returns a minimal status object. Detailed health information (including
 * database connectivity) is available via Spring Boot Actuator's /actuator/health
 * endpoint, which is configured to show no details publicly.
 *
 * <p>No authentication is required for this endpoint.
 */
@RestController
@RequestMapping("/api/v1")
public class HealthController {

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
            "status", "UP",
            "application", "smartlb-ai",
            "timestamp", Instant.now().toString()
        ));
    }
}
