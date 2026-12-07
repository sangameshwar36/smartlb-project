package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.security.*;
import com.smartlb.smartlb_ai.entity.IpAccessRule;
import com.smartlb.smartlb_ai.entity.ThreatIndicator;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.security.AutomatedSecurityResponseService;
import com.smartlb.smartlb_ai.service.security.DdosProtectionService;
import com.smartlb.smartlb_ai.service.security.ThreatIntelligenceService;
import com.smartlb.smartlb_ai.service.security.WafInspectionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/security")
@RequiredArgsConstructor
@Slf4j
public class SecurityOperationsController {

    private final AutomatedSecurityResponseService automatedResponseService;
    private final ThreatIntelligenceService threatService;
    private final DdosProtectionService ddosService;
    private final WafInspectionService wafService;
    private final TenantAccessValidator accessValidator;

    @GetMapping("/overview")
    @PreAuthorize("hasAnyRole('ADMIN', 'CUSTOMER', 'TENANT_ADMIN')")
    public ResponseEntity<SecurityPostureOverviewResponse> getOverview() {
        SecurityPostureOverviewResponse overview = automatedResponseService.getSecurityPostureOverview();
        return ResponseEntity.ok(overview);
    }

    @GetMapping("/threats")
    @PreAuthorize("hasAnyRole('ADMIN', 'CUSTOMER', 'TENANT_ADMIN')")
    public ResponseEntity<List<ThreatIndicatorResponse>> getThreats() {
        return ResponseEntity.ok(threatService.getActiveThreatIndicators());
    }

    @PostMapping("/threats")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ThreatIndicator> createThreatIndicator(
        @Valid @RequestBody ThreatIndicatorRequest request
    ) {
        ThreatIndicator indicator = threatService.registerThreatIndicator(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(indicator);
    }

    @DeleteMapping("/threats/{uuid}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deleteThreatIndicator(@PathVariable String uuid) {
        threatService.deactivateIndicator(uuid);
        return ResponseEntity.ok("Threat indicator deactivated.");
    }

    @GetMapping("/rules/ip")
    @PreAuthorize("hasAnyRole('ADMIN', 'CUSTOMER', 'TENANT_ADMIN')")
    public ResponseEntity<List<IpAccessRule>> listIpRules(@RequestParam(required = false) Long tenantId) {
        Long resolved = accessValidator.resolveTenantId(tenantId);
        return ResponseEntity.ok(ddosService.listRules(resolved));
    }

    @PostMapping("/rules/ip")
    @PreAuthorize("hasAnyRole('ADMIN', 'TENANT_ADMIN')")
    public ResponseEntity<IpAccessRule> createIpRule(
        @Valid @RequestBody IpAccessRuleRequest request,
        Authentication authentication
    ) {
        Long resolved = accessValidator.resolveTenantId(request.tenantId());
        IpAccessRuleRequest scoped = new IpAccessRuleRequest(
            resolved, request.websiteId(), request.cidrBlock(), request.action(), request.description(), request.expiresInMinutes()
        );
        String operator = authentication != null ? authentication.getName() : "ADMIN_OPERATOR";
        IpAccessRule rule = ddosService.createAccessRule(scoped, operator);
        return ResponseEntity.status(HttpStatus.CREATED).body(rule);
    }

    @DeleteMapping("/rules/ip/{uuid}")
    @PreAuthorize("hasAnyRole('ADMIN', 'TENANT_ADMIN')")
    public ResponseEntity<?> deleteIpRule(@PathVariable String uuid) {
        ddosService.deleteRule(uuid);
        return ResponseEntity.ok("IP rule deactivated.");
    }

    @PostMapping("/mitigate")
    @PreAuthorize("hasAnyRole('ADMIN', 'TENANT_ADMIN')")
    public ResponseEntity<Map<String, String>> executeMitigation(
        @Valid @RequestBody MitigationRequest request,
        Authentication authentication
    ) {
        String operator = authentication != null ? authentication.getName() : "ADMIN_OPERATOR";
        String result = automatedResponseService.executeMitigation(request, operator);
        return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", result));
    }

    @GetMapping("/waf/stats")
    @PreAuthorize("hasAnyRole('ADMIN', 'CUSTOMER', 'TENANT_ADMIN')")
    public ResponseEntity<Map<String, Long>> getWafStats() {
        return ResponseEntity.ok(wafService.getInterceptionStats());
    }
}
