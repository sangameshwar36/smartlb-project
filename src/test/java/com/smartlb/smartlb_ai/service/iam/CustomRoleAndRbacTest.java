package com.smartlb.smartlb_ai.service.iam;

import com.smartlb.smartlb_ai.dto.iam.AssignRoleRequest;
import com.smartlb.smartlb_ai.dto.iam.CustomRoleRequest;
import com.smartlb.smartlb_ai.dto.iam.CustomRoleResponse;
import com.smartlb.smartlb_ai.entity.CustomRole;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantMembership;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.MembershipRole;
import com.smartlb.smartlb_ai.enums.PermissionScope;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.exception.BadRequestException;
import com.smartlb.smartlb_ai.repository.CustomRoleRepository;
import com.smartlb.smartlb_ai.repository.TenantMembershipRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomRoleAndRbacTest {

    @Mock
    private CustomRoleRepository customRoleRepository;
    @Mock
    private TenantMembershipRepository membershipRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private TenantRepository tenantRepository;
    @Mock
    private TenantAccessValidator tenantAccessValidator;
    @Mock
    private AuditLoggingService auditLoggingService;

    @InjectMocks
    private CustomRoleService customRoleService;

    private Tenant tenant;
    private User adminUser;
    private User devOpsUser;
    private CustomRole devOpsRole;

    @BeforeEach
    void setUp() {
        tenant = Tenant.builder().id(200L).name("Cloud Corp").build();

        adminUser = User.builder()
            .id(1L)
            .email("admin@cloudcorp.com")
            .role(Role.ADMIN)
            .build();

        devOpsUser = User.builder()
            .id(2L)
            .email("devops@cloudcorp.com")
            .role(Role.CUSTOMER)
            .build();

        devOpsRole = CustomRole.builder()
            .id(10L)
            .tenantId(200L)
            .name("DevOps Engineer")
            .description("Can manage routing and canary deployments")
            .permissions(Set.of("websites:read", "canary:deploy", "policies:write"))
            .build();
    }

    @Test
    @DisplayName("Create custom role successfully persists role and permissions")
    void testCreateCustomRole_Success() {
        CustomRoleRequest req = CustomRoleRequest.builder()
            .name("Site Admin")
            .description("Full website access")
            .permissions(Set.of("websites:read", "websites:write"))
            .build();

        when(customRoleRepository.existsByTenantIdAndName(200L, "Site Admin")).thenReturn(false);
        when(tenantAccessValidator.getCurrentUser()).thenReturn(adminUser);
        when(customRoleRepository.save(any(CustomRole.class))).thenAnswer(inv -> {
            CustomRole r = inv.getArgument(0);
            r.setId(11L);
            return r;
        });

        CustomRoleResponse response = customRoleService.createRole(200L, req);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(11L);
        assertThat(response.getName()).isEqualTo("Site Admin");
        assertThat(response.getPermissions()).containsExactlyInAnyOrder("websites:read", "websites:write");
        verify(customRoleRepository).save(any(CustomRole.class));
    }

    @Test
    @DisplayName("Create custom role rejects duplicate role name in same tenant")
    void testCreateCustomRole_DuplicateNameRejected() {
        CustomRoleRequest req = CustomRoleRequest.builder()
            .name("DevOps Engineer")
            .permissions(Set.of("websites:read"))
            .build();

        when(customRoleRepository.existsByTenantIdAndName(200L, "DevOps Engineer")).thenReturn(true);

        assertThatThrownBy(() -> customRoleService.createRole(200L, req))
            .isInstanceOf(BadRequestException.class)
            .hasMessageContaining("already exists");
    }

    @Test
    @DisplayName("Assign role updates TenantMembership with target CustomRole")
    void testAssignRole_Success() {
        AssignRoleRequest req = AssignRoleRequest.builder()
            .userId(2L)
            .roleId(10L)
            .build();

        TenantMembership membership = TenantMembership.builder()
            .id(50L)
            .user(devOpsUser)
            .tenant(tenant)
            .membershipRole(MembershipRole.MEMBER)
            .active(true)
            .build();

        when(tenantAccessValidator.verifyAndGetTenant(200L)).thenReturn(tenant);
        when(userRepository.findById(2L)).thenReturn(Optional.of(devOpsUser));
        when(membershipRepository.findByUserAndTenant(devOpsUser, tenant)).thenReturn(Optional.of(membership));
        when(customRoleRepository.findByIdAndTenantId(10L, 200L)).thenReturn(Optional.of(devOpsRole));
        when(tenantAccessValidator.getCurrentUser()).thenReturn(adminUser);

        customRoleService.assignRole(200L, req);

        assertThat(membership.getCustomRole()).isEqualTo(devOpsRole);
        verify(membershipRepository).save(membership);
    }

    @Test
    @DisplayName("PermissionScope enum contains granular IAM scopes")
    void testPermissionScopeEnum() {
        assertThat(PermissionScope.WEBSITES_READ.getValue()).isEqualTo("websites:read");
        assertThat(PermissionScope.CANARY_DEPLOY.getValue()).isEqualTo("canary:deploy");
        assertThat(PermissionScope.IAM_MANAGE.getValue()).isEqualTo("iam:manage");
        assertThat(PermissionScope.FINOPS_READ.getValue()).isEqualTo("finops:read");
    }
}
