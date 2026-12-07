package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.iam.*;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.service.iam.ScimProvisioningService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value = "/scim/v2", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Slf4j
public class ScimProvisioningController {

    private final ScimProvisioningService scimProvisioningService;

    // ==========================================
    // SCIM 2.0 Users API
    // ==========================================

    @GetMapping("/Users")
    public ResponseEntity<ScimListResponse<ScimUserResponse>> getUsers(
        @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader,
        @RequestParam(value = "startIndex", defaultValue = "1") int startIndex,
        @RequestParam(value = "count", defaultValue = "100") int count,
        @RequestParam(value = "filter", required = false) String filter
    ) {
        Tenant tenant = scimProvisioningService.authenticateScimRequest(authHeader);
        return ResponseEntity.ok(scimProvisioningService.getUsers(tenant, startIndex, count, filter));
    }

    @GetMapping("/Users/{id}")
    public ResponseEntity<ScimUserResponse> getUser(
        @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader,
        @PathVariable("id") Long id
    ) {
        Tenant tenant = scimProvisioningService.authenticateScimRequest(authHeader);
        return ResponseEntity.ok(scimProvisioningService.getUser(tenant, id));
    }

    @PostMapping(value = "/Users", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ScimUserResponse> createUser(
        @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader,
        @RequestBody ScimUserRequest req
    ) {
        Tenant tenant = scimProvisioningService.authenticateScimRequest(authHeader);
        return ResponseEntity.status(HttpStatus.CREATED).body(scimProvisioningService.createUser(tenant, req));
    }

    @PutMapping(value = "/Users/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ScimUserResponse> updateUser(
        @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader,
        @PathVariable("id") Long id,
        @RequestBody ScimUserRequest req
    ) {
        Tenant tenant = scimProvisioningService.authenticateScimRequest(authHeader);
        return ResponseEntity.ok(scimProvisioningService.updateUser(tenant, id, req));
    }

    @PatchMapping(value = "/Users/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ScimUserResponse> patchUser(
        @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader,
        @PathVariable("id") Long id,
        @RequestBody ScimPatchRequest req
    ) {
        Tenant tenant = scimProvisioningService.authenticateScimRequest(authHeader);
        return ResponseEntity.ok(scimProvisioningService.patchUser(tenant, id, req));
    }

    @DeleteMapping("/Users/{id}")
    public ResponseEntity<Void> deleteUser(
        @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader,
        @PathVariable("id") Long id
    ) {
        Tenant tenant = scimProvisioningService.authenticateScimRequest(authHeader);
        scimProvisioningService.deprovisionUser(tenant, id);
        return ResponseEntity.noContent().build();
    }

    // ==========================================
    // SCIM 2.0 Groups API
    // ==========================================

    @GetMapping("/Groups")
    public ResponseEntity<ScimListResponse<ScimGroupResponse>> getGroups(
        @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader
    ) {
        Tenant tenant = scimProvisioningService.authenticateScimRequest(authHeader);
        return ResponseEntity.ok(scimProvisioningService.getGroups(tenant));
    }
}
