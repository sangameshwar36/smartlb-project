package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.iac.DeclarativeManifestDto;
import com.smartlb.smartlb_ai.dto.iac.IacApplyResult;
import com.smartlb.smartlb_ai.dto.iac.IacPlanResult;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.developer.DeclarativeConfigSyncService;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = DeclarativeIacController.class,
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
@Import(DeclarativeIacControllerTest.TestSecurityConfig.class)
@DisplayName("Phase 7.5 — DeclarativeIacController REST API Tests")
class DeclarativeIacControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private DeclarativeConfigSyncService syncService;

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("POST /api/v1/tenants/{tenantId}/iac/plan returns drift and plan summary")
    void testPlanEndpoint_Success() throws Exception {
        DeclarativeManifestDto manifest = DeclarativeManifestDto.builder()
            .spec(DeclarativeManifestDto.Spec.builder()
                .websites(List.of(
                    DeclarativeManifestDto.WebsiteSpecDto.builder()
                        .name("Storefront")
                        .domain("store.acmecorp.com")
                        .build()
                ))
                .build())
            .build();

        IacPlanResult plan = IacPlanResult.builder()
            .tenantId(10L)
            .driftDetected(true)
            .summary(IacPlanResult.IacPlanSummary.builder().createCount(1).build())
            .changes(List.of(
                new IacPlanResult.IacResourceChange("WEBSITE", "Storefront", "CREATE", "New website")
            ))
            .build();

        when(syncService.plan(eq(10L), any(DeclarativeManifestDto.class))).thenReturn(plan);

        mockMvc.perform(post("/api/v1/tenants/10/iac/plan")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(manifest)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tenantId").value(10))
            .andExpect(jsonPath("$.driftDetected").value(true))
            .andExpect(jsonPath("$.summary.createCount").value(1));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("POST /api/v1/tenants/{tenantId}/iac/apply reconciles configuration")
    void testApplyEndpoint_Success() throws Exception {
        DeclarativeManifestDto manifest = DeclarativeManifestDto.builder()
            .spec(DeclarativeManifestDto.Spec.builder().build())
            .build();

        IacApplyResult applyResult = IacApplyResult.builder()
            .tenantId(10L)
            .appliedAt(Instant.now())
            .success(true)
            .websitesReconciled(1)
            .backendsReconciled(2)
            .message("Applied successfully")
            .build();

        when(syncService.apply(eq(10L), any(DeclarativeManifestDto.class))).thenReturn(applyResult);

        mockMvc.perform(post("/api/v1/tenants/10/iac/apply")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(manifest)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.websitesReconciled").value(1));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("GET /api/v1/tenants/{tenantId}/iac/export returns live clean manifest")
    void testExportEndpoint_Success() throws Exception {
        DeclarativeManifestDto exportManifest = DeclarativeManifestDto.builder()
            .version("smartlb.ai/v1alpha1")
            .kind("TenantConfiguration")
            .metadata(DeclarativeManifestDto.Metadata.builder().tenantId(10L).name("Acme Config").build())
            .spec(DeclarativeManifestDto.Spec.builder().build())
            .build();

        when(syncService.export(10L)).thenReturn(exportManifest);

        mockMvc.perform(get("/api/v1/tenants/10/iac/export"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value("smartlb.ai/v1alpha1"))
            .andExpect(jsonPath("$.kind").value("TenantConfiguration"));
    }
}
