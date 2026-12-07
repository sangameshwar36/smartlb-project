package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.iam.*;
import com.smartlb.smartlb_ai.enums.PermissionScope;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.iam.CustomRoleService;
import com.smartlb.smartlb_ai.service.iam.EnterpriseSsoService;
import com.smartlb.smartlb_ai.service.iam.ScimProvisioningService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/iam")
@RequiredArgsConstructor
@Slf4j
public class EnterpriseIamController {

    private final EnterpriseSsoService enterpriseSsoService;
    private final CustomRoleService customRoleService;
    private final ScimProvisioningService scimProvisioningService;
    private final TenantAccessValidator tenantAccessValidator;

    // ==========================================
    // SSO / IdP Configuration Endpoints
    // ==========================================

    @GetMapping("/sso-config")
    public ResponseEntity<IdentityProviderConfigResponse> getIdpConfig(@PathVariable("tenantId") Long tenantId) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        return ResponseEntity.ok(enterpriseSsoService.getIdpConfig(tenantId));
    }

    @PutMapping("/sso-config")
    public ResponseEntity<IdentityProviderConfigResponse> saveIdpConfig(
        @PathVariable("tenantId") Long tenantId,
        @Valid @RequestBody IdentityProviderConfigRequest req
    ) {
        tenantAccessValidator.verifyPermission(tenantId, "iam:manage");
        String actor = tenantAccessValidator.getCurrentUser().getEmail();
        return ResponseEntity.ok(enterpriseSsoService.saveIdpConfig(tenantId, req, actor));
    }

    @DeleteMapping("/sso-config")
    public ResponseEntity<Void> deleteIdpConfig(@PathVariable("tenantId") Long tenantId) {
        tenantAccessValidator.verifyPermission(tenantId, "iam:manage");
        String actor = tenantAccessValidator.getCurrentUser().getEmail();
        enterpriseSsoService.deleteIdpConfig(tenantId, actor);
        return ResponseEntity.noContent().build();
    }

    // ==========================================
    // SCIM Bearer Tokens Endpoints
    // ==========================================

    @GetMapping("/scim-tokens")
    public ResponseEntity<List<ScimTokenResponse>> listScimTokens(@PathVariable("tenantId") Long tenantId) {
        return ResponseEntity.ok(scimProvisioningService.listTokens(tenantId));
    }

    @PostMapping("/scim-tokens")
    public ResponseEntity<ScimTokenCreatedResponse> createScimToken(
        @PathVariable("tenantId") Long tenantId,
        @Valid @RequestBody ScimTokenCreateRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(scimProvisioningService.createToken(tenantId, req));
    }

    @DeleteMapping("/scim-tokens/{tokenId}")
    public ResponseEntity<Void> revokeScimToken(
        @PathVariable("tenantId") Long tenantId,
        @PathVariable("tokenId") Long tokenId
    ) {
        scimProvisioningService.revokeToken(tenantId, tokenId);
        return ResponseEntity.noContent().build();
    }

    // ==========================================
    // Custom RBAC Endpoints
    // ==========================================

    @GetMapping("/custom-roles")
    public ResponseEntity<List<CustomRoleResponse>> listCustomRoles(@PathVariable("tenantId") Long tenantId) {
        return ResponseEntity.ok(customRoleService.getRoles(tenantId));
    }

    @GetMapping("/custom-roles/{roleId}")
    public ResponseEntity<CustomRoleResponse> getCustomRole(
        @PathVariable("tenantId") Long tenantId,
        @PathVariable("roleId") Long roleId
    ) {
        return ResponseEntity.ok(customRoleService.getRole(tenantId, roleId));
    }

    @PostMapping("/custom-roles")
    public ResponseEntity<CustomRoleResponse> createCustomRole(
        @PathVariable("tenantId") Long tenantId,
        @Valid @RequestBody CustomRoleRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(customRoleService.createRole(tenantId, req));
    }

    @PutMapping("/custom-roles/{roleId}")
    public ResponseEntity<CustomRoleResponse> updateCustomRole(
        @PathVariable("tenantId") Long tenantId,
        @PathVariable("roleId") Long roleId,
        @Valid @RequestBody CustomRoleRequest req
    ) {
        return ResponseEntity.ok(customRoleService.updateRole(tenantId, roleId, req));
    }

    @DeleteMapping("/custom-roles/{roleId}")
    public ResponseEntity<Void> deleteCustomRole(
        @PathVariable("tenantId") Long tenantId,
        @PathVariable("roleId") Long roleId
    ) {
        customRoleService.deleteRole(tenantId, roleId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/custom-roles/assign")
    public ResponseEntity<Void> assignCustomRole(
        @PathVariable("tenantId") Long tenantId,
        @Valid @RequestBody AssignRoleRequest req
    ) {
        customRoleService.assignRole(tenantId, req);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/permissions")
    public ResponseEntity<List<Map<String, String>>> listAvailablePermissions(@PathVariable("tenantId") Long tenantId) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        List<Map<String, String>> scopes = Arrays.stream(PermissionScope.values())
            .map(s -> Map.of("value", s.getValue(), "description", s.getDescription(), "name", s.name()))
            .collect(Collectors.toList());
        return ResponseEntity.ok(scopes);
    }
}
