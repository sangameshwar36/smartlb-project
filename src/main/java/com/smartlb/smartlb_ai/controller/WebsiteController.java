package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.CreateWebsiteRequest;
import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.UpdateWebsiteRequest;
import com.smartlb.smartlb_ai.dto.WebsiteDomainVerificationResponse;
import com.smartlb.smartlb_ai.dto.WebsiteResponse;
import com.smartlb.smartlb_ai.service.WebsiteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for managing websites within a tenant boundary.
 */
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/websites")
@RequiredArgsConstructor
public class WebsiteController {

    private final WebsiteService websiteService;

    @PostMapping
    public ResponseEntity<WebsiteResponse> createWebsite(
        @PathVariable Long tenantId,
        @Valid @RequestBody CreateWebsiteRequest request
    ) {
        WebsiteResponse response = websiteService.createWebsite(tenantId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<PageResponse<WebsiteResponse>> getWebsites(
        @PathVariable Long tenantId,
        @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(websiteService.getWebsites(tenantId, pageable));
    }

    @GetMapping("/{websiteId}")
    public ResponseEntity<WebsiteResponse> getWebsite(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        return ResponseEntity.ok(websiteService.getWebsiteById(tenantId, websiteId));
    }

    @PutMapping("/{websiteId}")
    public ResponseEntity<WebsiteResponse> updateWebsite(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @Valid @RequestBody UpdateWebsiteRequest request
    ) {
        return ResponseEntity.ok(websiteService.updateWebsite(tenantId, websiteId, request));
    }

    @PostMapping("/{websiteId}/verify-domain")
    public ResponseEntity<WebsiteDomainVerificationResponse> verifyDomain(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        return ResponseEntity.ok(websiteService.verifyDomain(tenantId, websiteId));
    }

    @DeleteMapping("/{websiteId}")
    public ResponseEntity<Void> deleteWebsite(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId
    ) {
        websiteService.deleteWebsite(tenantId, websiteId);
        return ResponseEntity.noContent().build();
    }
}
