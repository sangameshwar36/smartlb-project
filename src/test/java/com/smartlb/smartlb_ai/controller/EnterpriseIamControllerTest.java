package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.iam.*;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.enums.SsoProtocol;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.iam.CustomRoleService;
import com.smartlb.smartlb_ai.service.iam.EnterpriseSsoService;
import com.smartlb.smartlb_ai.service.iam.ScimProvisioningService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = EnterpriseIamController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {
            JwtAuthenticationFilter.class,
            JwtTokenProvider.class,
            JwtAuthenticationEntryPoint.class,
            ApiKeyAuthenticationFilter.class
        }
    )
)
@Import(EnterpriseIamControllerTest.TestSecurityConfig.class)
@DisplayName("Phase 7.4 — EnterpriseIamController REST API Tests")
class EnterpriseIamControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private EnterpriseSsoService enterpriseSsoService;
    @MockitoBean private CustomRoleService customRoleService;
    @MockitoBean private ScimProvisioningService scimProvisioningService;
    @MockitoBean private TenantAccessValidator tenantAccessValidator;

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("GET /api/v1/tenants/{tenantId}/iam/sso-config returns IdP configuration")
    void testGetSsoConfig_Success() throws Exception {
        IdentityProviderConfigResponse resp = IdentityProviderConfigResponse.builder()
            .id(1L)
            .tenantId(10L)
            .corporateEmailDomain("acme.corp")
            .protocol(SsoProtocol.SAML2)
            .enabled(true)
            .jitProvisioningEnabled(true)
            .entityId("https://idp.acme.corp")
            .ssoUrl("https://idp.acme.corp/sso")
            .build();

        when(enterpriseSsoService.getIdpConfig(10L)).thenReturn(resp);

        mockMvc.perform(get("/api/v1/tenants/10/iam/sso-config"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.corporateEmailDomain").value("acme.corp"))
            .andExpect(jsonPath("$.protocol").value("SAML2"))
            .andExpect(jsonPath("$.enabled").value(true));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("GET /api/v1/tenants/{tenantId}/iam/custom-roles returns list of roles")
    void testListCustomRoles_Success() throws Exception {
        CustomRoleResponse role1 = CustomRoleResponse.builder()
            .id(1L)
            .tenantId(10L)
            .name("SRE Lead")
            .description("Can view telemetry and deploy canaries")
            .permissions(Set.of("finops:read", "canary:deploy"))
            .build();

        when(customRoleService.getRoles(10L)).thenReturn(List.of(role1));

        mockMvc.perform(get("/api/v1/tenants/10/iam/custom-roles"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].name").value("SRE Lead"))
            .andExpect(jsonPath("$[0].permissions").isArray());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("POST /api/v1/tenants/{tenantId}/iam/custom-roles creates new custom role")
    void testCreateCustomRole_Success() throws Exception {
        CustomRoleRequest req = CustomRoleRequest.builder()
            .name("DevOps")
            .description("DevOps role")
            .permissions(Set.of("canary:deploy", "websites:read"))
            .build();

        CustomRoleResponse created = CustomRoleResponse.builder()
            .id(5L)
            .tenantId(10L)
            .name("DevOps")
            .description("DevOps role")
            .permissions(Set.of("canary:deploy", "websites:read"))
            .build();

        when(customRoleService.createRole(eq(10L), any(CustomRoleRequest.class))).thenReturn(created);

        mockMvc.perform(post("/api/v1/tenants/10/iam/custom-roles")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(5))
            .andExpect(jsonPath("$.name").value("DevOps"));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("GET /api/v1/tenants/{tenantId}/iam/scim-tokens returns token list")
    void testListScimTokens_Success() throws Exception {
        ScimTokenResponse t = ScimTokenResponse.builder()
            .id(1L)
            .tenantId(10L)
            .name("Okta Token")
            .tokenPrefix("scim_live_12345678")
            .active(true)
            .createdAt(Instant.now())
            .build();

        when(scimProvisioningService.listTokens(10L)).thenReturn(List.of(t));

        mockMvc.perform(get("/api/v1/tenants/10/iam/scim-tokens"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].name").value("Okta Token"))
            .andExpect(jsonPath("$[0].tokenPrefix").value("scim_live_12345678"));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("GET /api/v1/tenants/{tenantId}/iam/permissions returns all permission scopes")
    void testListPermissions_Success() throws Exception {
        mockMvc.perform(get("/api/v1/tenants/10/iam/permissions"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].value").exists())
            .andExpect(jsonPath("$[0].description").exists());
    }
}
