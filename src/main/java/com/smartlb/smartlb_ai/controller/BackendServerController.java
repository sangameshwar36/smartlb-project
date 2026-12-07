package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.*;
import com.smartlb.smartlb_ai.service.BackendServerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for managing backend server instances for a website.
 */
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/websites/{websiteId}/servers")
public class BackendServerController {

    private final BackendServerService backendServerService;

    public BackendServerController(BackendServerService backendServerService) {
        this.backendServerService = backendServerService;
    }

    @PostMapping
    public ResponseEntity<BackendServerResponse> registerServer(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @Valid @RequestBody CreateBackendServerRequest request
    ) {
        BackendServerResponse response = backendServerService.registerServer(tenantId, websiteId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<PageResponse<BackendServerResponse>> getServers(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        return ResponseEntity.ok(backendServerService.getServers(tenantId, websiteId, pageable));
    }

    @GetMapping("/{serverId}")
    public ResponseEntity<BackendServerResponse> getServer(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long serverId
    ) {
        return ResponseEntity.ok(backendServerService.getServerById(tenantId, websiteId, serverId));
    }

    @PutMapping("/{serverId}")
    public ResponseEntity<BackendServerResponse> updateServer(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long serverId,
        @Valid @RequestBody UpdateBackendServerRequest request
    ) {
        return ResponseEntity.ok(backendServerService.updateServer(tenantId, websiteId, serverId, request));
    }

    @PatchMapping("/{serverId}/status")
    public ResponseEntity<BackendServerResponse> updateServerStatus(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long serverId,
        @Valid @RequestBody UpdateBackendServerStatusRequest request
    ) {
        return ResponseEntity.ok(backendServerService.updateServerStatus(tenantId, websiteId, serverId, request));
    }

    @DeleteMapping("/{serverId}")
    public ResponseEntity<Void> deleteServer(
        @PathVariable Long tenantId,
        @PathVariable Long websiteId,
        @PathVariable Long serverId
    ) {
        backendServerService.deleteServer(tenantId, websiteId, serverId);
        return ResponseEntity.noContent().build();
    }
}
