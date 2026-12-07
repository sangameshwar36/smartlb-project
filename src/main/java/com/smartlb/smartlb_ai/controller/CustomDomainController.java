package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.domain.CustomDomainResponse;
import com.smartlb.smartlb_ai.dto.domain.DomainVerificationResult;
import com.smartlb.smartlb_ai.dto.domain.RegisterCustomDomainRequest;
import com.smartlb.smartlb_ai.dto.domain.VerifyDomainResponse;
import com.smartlb.smartlb_ai.service.domain.CustomDomainService;
import com.smartlb.smartlb_ai.service.domain.TenantDomainVerificationService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/websites/{websiteId}/domains")
public class CustomDomainController {

    private final CustomDomainService customDomainService;
    private final TenantDomainVerificationService tenantDomainVerificationService;

    @Autowired
    public CustomDomainController(
        CustomDomainService customDomainService,
        TenantDomainVerificationService tenantDomainVerificationService
    ) {
        this.customDomainService = customDomainService;
        this.tenantDomainVerificationService = tenantDomainVerificationService;
    }

    @PostMapping
    public ResponseEntity<CustomDomainResponse> registerCustomDomain(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @Valid @RequestBody RegisterCustomDomainRequest request
    ) {
        CustomDomainResponse response = customDomainService.registerCustomDomain(tenantId, websiteId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<CustomDomainResponse>> listDomains(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        List<CustomDomainResponse> domains = customDomainService.getDomainsForWebsite(tenantId, websiteId);
        return ResponseEntity.ok(domains);
    }

    @PostMapping("/{domainId}/verify")
    public ResponseEntity<VerifyDomainResponse> verifyDomain(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long domainId,
        @RequestParam(defaultValue = "true") boolean simulatedSuccess
    ) {
        VerifyDomainResponse response = customDomainService.verifyDomainOwnership(tenantId, domainId, simulatedSuccess);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{domainId}/verify-dns")
    public ResponseEntity<DomainVerificationResult> verifyDnsOwnership(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long domainId,
        @RequestParam(defaultValue = "true") boolean simulatedDnsMatch
    ) {
        DomainVerificationResult result = tenantDomainVerificationService.verifyTenantDomain(tenantId, domainId, simulatedDnsMatch);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/{domainId}/activate")
    public ResponseEntity<CustomDomainResponse> activateDomain(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long domainId
    ) {
        CustomDomainResponse response = customDomainService.activateDomain(tenantId, domainId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{domainId}/deactivate")
    public ResponseEntity<CustomDomainResponse> deactivateDomain(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long domainId
    ) {
        CustomDomainResponse response = customDomainService.deactivateDomain(tenantId, domainId);
        return ResponseEntity.ok(response);
    }
}

