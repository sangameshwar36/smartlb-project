package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.developer.ApiKeyCreateRequest;
import com.smartlb.smartlb_ai.dto.developer.ApiKeyCreateResult;
import com.smartlb.smartlb_ai.dto.developer.ApiKeyResponse;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.developer.ApiKeyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/api-keys")
@RequiredArgsConstructor
@Slf4j
public class ApiKeyController {

    private final ApiKeyService apiKeyService;
    private final TenantAccessValidator accessValidator;

    @GetMapping
    public ResponseEntity<Page<ApiKeyResponse>> getApiKeys(
        @PathVariable Long tenantId,
        @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(apiKeyService.getTenantKeys(tenantId, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiKeyResponse> getApiKeyById(
        @PathVariable Long tenantId,
        @PathVariable Long id
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(apiKeyService.getKeyById(id, tenantId));
    }

    @PostMapping
    public ResponseEntity<ApiKeyCreateResult> createApiKey(
        @PathVariable Long tenantId,
        @Valid @RequestBody ApiKeyCreateRequest req
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        User currentUser = accessValidator.getCurrentUser();
        ApiKeyCreateResult result = apiKeyService.createApiKey(tenantId, currentUser.getId(), currentUser.getEmail(), req);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiKeyResponse> revokeApiKey(
        @PathVariable Long tenantId,
        @PathVariable Long id
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        User currentUser = accessValidator.getCurrentUser();
        ApiKeyResponse revoked = apiKeyService.revokeKey(id, tenantId, currentUser.getEmail());
        return ResponseEntity.ok(revoked);
    }

    @PostMapping("/{id}/rotate")
    public ResponseEntity<ApiKeyCreateResult> rotateApiKey(
        @PathVariable Long tenantId,
        @PathVariable Long id
    ) {
        accessValidator.verifyTenantAccess(tenantId);
        User currentUser = accessValidator.getCurrentUser();
        ApiKeyCreateResult result = apiKeyService.rotateKey(id, tenantId, currentUser.getId(), currentUser.getEmail());
        return ResponseEntity.ok(result);
    }
}

