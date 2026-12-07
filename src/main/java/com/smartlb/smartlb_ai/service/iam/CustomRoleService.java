package com.smartlb.smartlb_ai.service.iam;

import com.smartlb.smartlb_ai.dto.iam.AssignRoleRequest;
import com.smartlb.smartlb_ai.dto.iam.CustomRoleRequest;
import com.smartlb.smartlb_ai.dto.iam.CustomRoleResponse;
import com.smartlb.smartlb_ai.entity.CustomRole;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantMembership;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.exception.BadRequestException;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.CustomRoleRepository;
import com.smartlb.smartlb_ai.repository.TenantMembershipRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CustomRoleService {

    private final CustomRoleRepository customRoleRepository;
    private final TenantMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final TenantAccessValidator tenantAccessValidator;
    private final AuditLoggingService auditLoggingService;

    @Transactional(readOnly = true)
    public List<CustomRoleResponse> getRoles(Long tenantId) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        return customRoleRepository.findByTenantId(tenantId).stream()
            .map(this::mapToResponse)
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public CustomRoleResponse getRole(Long tenantId, Long roleId) {
        tenantAccessValidator.verifyTenantAccess(tenantId);
        CustomRole role = customRoleRepository.findByIdAndTenantId(roleId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Custom role not found: " + roleId));
        return mapToResponse(role);
    }

    @Transactional
    public CustomRoleResponse createRole(Long tenantId, CustomRoleRequest req) {
        tenantAccessValidator.verifyPermission(tenantId, "iam:manage");
        if (customRoleRepository.existsByTenantIdAndName(tenantId, req.getName().trim())) {
            throw new BadRequestException("Role with name '" + req.getName() + "' already exists in this tenant");
        }

        CustomRole role = CustomRole.builder()
            .tenantId(tenantId)
            .name(req.getName().trim())
            .description(req.getDescription())
            .permissions(req.getPermissions() != null ? req.getPermissions() : java.util.Collections.emptySet())
            .build();

        CustomRole saved = customRoleRepository.save(role);

        User actor = tenantAccessValidator.getCurrentUser();
        auditLoggingService.logEvent(
            AuditCategory.AUTHORIZATION,
            "CUSTOM_ROLE_CREATED",
            actor.getEmail(),
            actor.getRole().name(),
            actor.getId(),
            tenantId,
            "CustomRole",
            String.valueOf(saved.getId()),
            AuditStatus.SUCCESS,
            Map.of("roleName", saved.getName(), "permissionsCount", saved.getPermissions().size()),
            null,
            null
        );

        return mapToResponse(saved);
    }

    @Transactional
    public CustomRoleResponse updateRole(Long tenantId, Long roleId, CustomRoleRequest req) {
        tenantAccessValidator.verifyPermission(tenantId, "iam:manage");
        CustomRole role = customRoleRepository.findByIdAndTenantId(roleId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Custom role not found: " + roleId));

        role.setName(req.getName().trim());
        role.setDescription(req.getDescription());
        if (req.getPermissions() != null) {
            role.setPermissions(req.getPermissions());
        }

        CustomRole updated = customRoleRepository.save(role);

        User actor = tenantAccessValidator.getCurrentUser();
        auditLoggingService.logEvent(
            AuditCategory.AUTHORIZATION,
            "CUSTOM_ROLE_UPDATED",
            actor.getEmail(),
            actor.getRole().name(),
            actor.getId(),
            tenantId,
            "CustomRole",
            String.valueOf(updated.getId()),
            AuditStatus.SUCCESS,
            Map.of("roleName", updated.getName(), "permissionsCount", updated.getPermissions().size()),
            null,
            null
        );

        return mapToResponse(updated);
    }

    @Transactional
    public void deleteRole(Long tenantId, Long roleId) {
        tenantAccessValidator.verifyPermission(tenantId, "iam:manage");
        CustomRole role = customRoleRepository.findByIdAndTenantId(roleId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Custom role not found: " + roleId));

        customRoleRepository.delete(role);

        User actor = tenantAccessValidator.getCurrentUser();
        auditLoggingService.logEvent(
            AuditCategory.AUTHORIZATION,
            "CUSTOM_ROLE_DELETED",
            actor.getEmail(),
            actor.getRole().name(),
            actor.getId(),
            tenantId,
            "CustomRole",
            String.valueOf(roleId),
            AuditStatus.SUCCESS,
            Map.of("roleName", role.getName()),
            null,
            null
        );
    }

    @Transactional
    public void assignRole(Long tenantId, AssignRoleRequest req) {
        tenantAccessValidator.verifyPermission(tenantId, "iam:manage");
        Tenant tenant = tenantAccessValidator.verifyAndGetTenant(tenantId);
        User targetUser = userRepository.findById(req.getUserId())
            .orElseThrow(() -> new ResourceNotFoundException("Target user not found: " + req.getUserId()));

        TenantMembership membership = membershipRepository.findByUserAndTenant(targetUser, tenant)
            .orElseThrow(() -> new ResourceNotFoundException("User " + req.getUserId() + " is not a member of tenant " + tenantId));

        CustomRole role = null;
        if (req.getRoleId() != null) {
            role = customRoleRepository.findByIdAndTenantId(req.getRoleId(), tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Custom role not found: " + req.getRoleId()));
        }

        membership.setCustomRole(role);
        membershipRepository.save(membership);

        User actor = tenantAccessValidator.getCurrentUser();
        auditLoggingService.logEvent(
            AuditCategory.AUTHORIZATION,
            "ROLE_ASSIGNMENT_CHANGED",
            actor.getEmail(),
            actor.getRole().name(),
            actor.getId(),
            tenantId,
            "TenantMembership",
            String.valueOf(membership.getId()),
            AuditStatus.SUCCESS,
            Map.of("targetUser", targetUser.getEmail(), "roleName", role != null ? role.getName() : "DEFAULT_MEMBER"),
            null,
            null
        );
    }

    private CustomRoleResponse mapToResponse(CustomRole role) {
        return CustomRoleResponse.builder()
            .id(role.getId())
            .tenantId(role.getTenantId())
            .name(role.getName())
            .description(role.getDescription())
            .permissions(role.getPermissions())
            .createdAt(role.getCreatedAt())
            .updatedAt(role.getUpdatedAt())
            .build();
    }
}
