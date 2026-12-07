package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.CreateTenantRequest;
import com.smartlb.smartlb_ai.dto.TenantResponse;
import com.smartlb.smartlb_ai.dto.UpdateTenantRequest;
import com.smartlb.smartlb_ai.service.TenantService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Tenant management endpoints.
 *
 * <p>All endpoints require authentication (enforced by SecurityConfig).
 * Tenant isolation is enforced at the service layer.
 */
@RestController
@RequestMapping("/api/v1/tenants")
public class TenantController {

    private final TenantService tenantService;

    public TenantController(TenantService tenantService) {
        this.tenantService = tenantService;
    }

    /**
     * Create a new tenant.
     * The authenticated user becomes the tenant OWNER.
     *
     * @param request tenant name and slug
     * @return 201 Created with tenant details
     */
    @PostMapping
    public ResponseEntity<TenantResponse> createTenant(
        @Valid @RequestBody CreateTenantRequest request
    ) {
        TenantResponse response = tenantService.createTenant(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Return all tenants accessible to the current user.
     * ADMINs see all tenants; CUSTOMERs see only their own.
     *
     * @return 200 OK with list of accessible tenants
     */
    @GetMapping("/me")
    public ResponseEntity<List<TenantResponse>> getMyTenants() {
        return ResponseEntity.ok(tenantService.getMyTenants());
    }

    /**
     * Return details for a specific tenant.
     * Access is verified against TenantMembership.
     *
     * @param tenantId the tenant ID
     * @return 200 OK with tenant details, or 403 if not a member
     */
    @GetMapping("/{tenantId}")
    public ResponseEntity<TenantResponse> getTenant(@PathVariable Long tenantId) {
        return ResponseEntity.ok(tenantService.getTenantById(tenantId));
    }

    /**
     * Update mutable fields of a tenant.
     * Requires OWNER membership or ADMIN role.
     *
     * @param tenantId the tenant ID
     * @param request  fields to update
     * @return 200 OK with updated tenant
     */
    @PutMapping("/{tenantId}")
    public ResponseEntity<TenantResponse> updateTenant(
        @PathVariable Long tenantId,
        @Valid @RequestBody UpdateTenantRequest request
    ) {
        return ResponseEntity.ok(tenantService.updateTenant(tenantId, request));
    }

    /**
     * Administrative endpoint — list all tenants regardless of membership.
     * Restricted to ADMIN role.
     *
     * @return 200 OK with all tenants
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<TenantResponse>> getAllTenants() {
        return ResponseEntity.ok(tenantService.getMyTenants());
    }
}
