package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.developer.ApiKeyCreateRequest;
import com.smartlb.smartlb_ai.dto.developer.ApiKeyCreateResult;
import com.smartlb.smartlb_ai.dto.developer.ApiKeyResponse;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.ApiKeyScope;
import com.smartlb.smartlb_ai.enums.Role;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.developer.ApiKeyService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = ApiKeyController.class,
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
@Import(ApiKeyControllerTest.TestSecurityConfig.class)
@DisplayName("ApiKeyController REST API Tests")
class ApiKeyControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean private ApiKeyService apiKeyService;
    @MockitoBean private TenantAccessValidator accessValidator;

    @Test
    @WithMockUser(username = "customer@smartlb.ai", roles = "CUSTOMER")
    @DisplayName("GET /api/v1/tenants/1/api-keys returns paginated keys")
    void testGetApiKeys() throws Exception {
        ApiKeyResponse resp = new ApiKeyResponse(
            1L, 1L, "CI Key", "Deployments", "slb_live_test1234...",
            Set.of(ApiKeyScope.WEBSITE_READ), 50.0, null, false, null, Instant.now()
        );

        when(apiKeyService.getTenantKeys(eq(1L), any()))
            .thenReturn(new PageImpl<>(List.of(resp), PageRequest.of(0, 20), 1));

        mockMvc.perform(get("/api/v1/tenants/1/api-keys"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].name").value("CI Key"))
            .andExpect(jsonPath("$.content[0].keyPrefix").value("slb_live_test1234..."));
    }

    @Test
    @WithMockUser(username = "customer@smartlb.ai", roles = "CUSTOMER")
    @DisplayName("POST /api/v1/tenants/1/api-keys creates new key and returns raw secret once")
    void testCreateApiKey() throws Exception {
        User user = User.builder().id(5L).email("customer@smartlb.ai").role(Role.CUSTOMER).build();
        when(accessValidator.getCurrentUser()).thenReturn(user);

        ApiKeyResponse resp = new ApiKeyResponse(
            2L, 1L, "New Automation Key", "Desc", "slb_live_new12345...",
            Set.of(ApiKeyScope.WEBSITE_READ, ApiKeyScope.WEBSITE_WRITE),
            100.0, null, false, null, Instant.now()
        );
        ApiKeyCreateResult result = new ApiKeyCreateResult(resp, "slb_live_abcdef1234567890abcdef1234567890");

        when(apiKeyService.createApiKey(eq(1L), eq(5L), eq("customer@smartlb.ai"), any()))
            .thenReturn(result);

        ApiKeyCreateRequest req = new ApiKeyCreateRequest(
            "New Automation Key",
            "Desc",
            Set.of(ApiKeyScope.WEBSITE_READ, ApiKeyScope.WEBSITE_WRITE),
            30,
            100.0
        );

        mockMvc.perform(post("/api/v1/tenants/1/api-keys")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.rawApiKey").value("slb_live_abcdef1234567890abcdef1234567890"))
            .andExpect(jsonPath("$.apiKey.name").value("New Automation Key"));
    }

    @Test
    @WithMockUser(username = "customer@smartlb.ai", roles = "CUSTOMER")
    @DisplayName("DELETE /api/v1/tenants/1/api-keys/{id} revokes key")
    void testRevokeApiKey() throws Exception {
        User user = User.builder().id(5L).email("customer@smartlb.ai").build();
        when(accessValidator.getCurrentUser()).thenReturn(user);

        ApiKeyResponse resp = new ApiKeyResponse(
            2L, 1L, "Revoked Key", "Desc", "slb_live_rev12345...",
            Set.of(ApiKeyScope.WEBSITE_READ), 50.0, null, true, null, Instant.now()
        );
        when(apiKeyService.revokeKey(2L, 1L, "customer@smartlb.ai")).thenReturn(resp);

        mockMvc.perform(delete("/api/v1/tenants/1/api-keys/2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.revoked").value(true));
    }
}

