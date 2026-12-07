package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.gtm.GlobalRoutingConfigRequest;
import com.smartlb.smartlb_ai.dto.gtm.GlobalRoutingConfigResponse;
import com.smartlb.smartlb_ai.dto.gtm.GlobalRoutingDecisionResponse;
import com.smartlb.smartlb_ai.service.region.GlobalTrafficRoutingService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/global-routing")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminGlobalRoutingController {

    private final GlobalTrafficRoutingService globalRoutingService;

    @GetMapping("/config")
    public ResponseEntity<GlobalRoutingConfigResponse> getConfig(
        @RequestParam(required = false) Long websiteId
    ) {
        return ResponseEntity.ok(globalRoutingService.getGlobalRoutingConfig(websiteId));
    }

    @PutMapping("/config")
    public ResponseEntity<GlobalRoutingConfigResponse> saveConfig(
        @Valid @RequestBody GlobalRoutingConfigRequest req
    ) {
        return ResponseEntity.ok(globalRoutingService.saveOrUpdateGlobalRoutingConfig(req));
    }

    @PostMapping("/decide")
    public ResponseEntity<GlobalRoutingDecisionResponse> evaluateRoutingDecision(
        @RequestParam(required = false) Long websiteId,
        HttpServletRequest request
    ) {
        String clientIp = request.getHeader("X-Forwarded-For");
        if (clientIp == null || clientIp.isBlank()) {
            clientIp = request.getRemoteAddr();
        }
        return ResponseEntity.ok(globalRoutingService.resolveTargetRegion(websiteId, clientIp));
    }
}

