package com.smartlb.smartlb_ai.service.iam;

import com.smartlb.smartlb_ai.dto.iam.*;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.TenantMembership;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.MembershipRole;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.exception.AccessDeniedException;
import com.smartlb.smartlb_ai.repository.CustomRoleRepository;
import com.smartlb.smartlb_ai.repository.ScimTokenRepository;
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
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ScimProvisioningServiceTest {

    @Mock
    private ScimTokenRepository scimTokenRepository;
    @Mock
    private TenantRepository tenantRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private TenantMembershipRepository membershipRepository;
    @Mock
    private CustomRoleRepository customRoleRepository;
    @Mock
    private TenantAccessValidator tenantAccessValidator;
    @Mock
    private AuditLoggingService auditLoggingService;
    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private ScimProvisioningService scimService;

    private Tenant tenant;
    private User admin;
    private User existingUser;

    @BeforeEach
    void setUp() {
        tenant = Tenant.builder().id(300L).name("Enterprise Inc").build();
        admin = User.builder().id(1L).email("admin@ent.com").role(Role.ADMIN).build();
        existingUser = User.builder().id(20L).email("scim.user@ent.com").fullName("Scim User").role(Role.CUSTOMER).build();
    }

    @Test
    @DisplayName("Create SCIM Bearer token returns raw token and persists hash")
    void testCreateToken_Success() {
        ScimTokenCreateRequest req = ScimTokenCreateRequest.builder()
            .name("Okta Provisioner")
            .expiresAt(Instant.now().plusSeconds(86400 * 30))
            .build();

        when(tenantAccessValidator.getCurrentUser()).thenReturn(admin);
        when(scimTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ScimTokenCreatedResponse response = scimService.createToken(300L, req);

        assertThat(response).isNotNull();
        assertThat(response.getRawToken()).startsWith("scim_live_");
        assertThat(response.getTokenPrefix()).startsWith("scim_live_");
        assertThat(response.isActive()).isTrue();
    }

    @Test
    @DisplayName("Authenticate SCIM request rejects missing or invalid header")
    void testAuthenticateScim_InvalidHeader() {
        assertThatThrownBy(() -> scimService.authenticateScimRequest(null))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("Missing or invalid SCIM Bearer token");

        assertThatThrownBy(() -> scimService.authenticateScimRequest("Basic 12345"))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Provision SCIM user creates user and tenant membership")
    void testCreateUser_Success() {
        ScimUserRequest req = ScimUserRequest.builder()
            .userName("new.employee@ent.com")
            .name(ScimUserRequest.Name.builder().givenName("New").familyName("Employee").build())
            .active(true)
            .build();

        when(userRepository.findByEmail("new.employee@ent.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("hashed-pw");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(99L);
            return u;
        });
        when(membershipRepository.findByUserAndTenant(any(User.class), eq(tenant))).thenReturn(Optional.empty());
        when(membershipRepository.save(any(TenantMembership.class))).thenAnswer(inv -> {
            TenantMembership tm = inv.getArgument(0);
            tm.setId(100L);
            return tm;
        });

        ScimUserResponse response = scimService.createUser(tenant, req);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo("99");
        assertThat(response.getUserName()).isEqualTo("new.employee@ent.com");
        assertThat(response.isActive()).isTrue();
        assertThat(response.getSchemas()).contains("urn:ietf:params:scim:schemas:core:2.0:User");
    }

    @Test
    @DisplayName("SCIM deprovision user marks membership inactive")
    void testDeprovisionUser_Success() {
        TenantMembership membership = TenantMembership.builder()
            .id(101L)
            .user(existingUser)
            .tenant(tenant)
            .membershipRole(MembershipRole.MEMBER)
            .active(true)
            .build();

        when(userRepository.findById(20L)).thenReturn(Optional.of(existingUser));
        when(membershipRepository.findByUserAndTenant(existingUser, tenant)).thenReturn(Optional.of(membership));

        scimService.deprovisionUser(tenant, 20L);

        assertThat(membership.isActive()).isFalse();
        verify(membershipRepository).save(membership);
    }

    @Test
    @DisplayName("SCIM patch user can deactivate user account")
    void testPatchUser_Deactivate() {
        TenantMembership membership = TenantMembership.builder()
            .id(101L)
            .user(existingUser)
            .tenant(tenant)
            .membershipRole(MembershipRole.MEMBER)
            .active(true)
            .build();

        ScimPatchRequest patch = ScimPatchRequest.builder()
            .Operations(List.of(
                ScimPatchRequest.Operation.builder()
                    .op("replace")
                    .path("active")
                    .value(false)
                    .build()
            ))
            .build();

        when(userRepository.findById(20L)).thenReturn(Optional.of(existingUser));
        when(membershipRepository.findByUserAndTenant(existingUser, tenant)).thenReturn(Optional.of(membership));
        when(membershipRepository.save(membership)).thenReturn(membership);

        ScimUserResponse response = scimService.patchUser(tenant, 20L, patch);

        assertThat(response.isActive()).isFalse();
        assertThat(membership.isActive()).isFalse();
    }
}
