package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.developer.DeveloperAnalyticsResponse;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.developer.DeveloperAnalyticsService;
import com.smartlb.smartlb_ai.service.developer.OpenApiDocumentationService;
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

import java.util.Collections;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = DeveloperPortalController.class,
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
@Import(DeveloperPortalControllerTest.TestSecurityConfig.class)
@DisplayName("DeveloperPortalController REST API Tests")
class DeveloperPortalControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DeveloperAnalyticsService analyticsService;

    @MockitoBean
    private OpenApiDocumentationService openApiDocumentationService;

    @MockitoBean
    private TenantAccessValidator accessValidator;

    @Test
    @WithMockUser(username = "customer@smartlb.ai", roles = "CUSTOMER")
    @DisplayName("GET /api/v1/tenants/{tenantId}/developer/analytics returns analytics response")
    void getDeveloperAnalytics_ReturnsOk() throws Exception {
        doNothing().when(accessValidator).verifyTenantAccess(1L);

        DeveloperAnalyticsResponse response = new DeveloperAnalyticsResponse(
            1000L, 950L, 50L, 5L, 45.2,
            Map.of("/api/v1/websites", 800L),
            Map.of("200", 950L, "429", 5L),
            9L, 1L
        );

        when(analyticsService.getAnalytics(eq(1L), eq(7))).thenReturn(response);

        mockMvc.perform(get("/api/v1/tenants/1/developer/analytics?days=7")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalRequests").value(1000))
            .andExpect(jsonPath("$.rateLimitViolations").value(5));
    }

    @Test
    @WithMockUser(username = "customer@smartlb.ai", roles = "CUSTOMER")
    @DisplayName("GET /api/v1/tenants/{tenantId}/developer/openapi.json returns openapi definition")
    void getOpenApiSpec_ReturnsOk() throws Exception {
        doNothing().when(accessValidator).verifyTenantAccess(1L);
        when(openApiDocumentationService.getOpenApiSpec()).thenReturn(Map.of("openapi", "3.0.3", "info", Map.of("title", "SmartLB-AI API")));

        mockMvc.perform(get("/api/v1/tenants/1/developer/openapi.json")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.openapi").value("3.0.3"))
            .andExpect(jsonPath("$.info.title").value("SmartLB-AI API"));
    }

    @Test
    @WithMockUser(username = "customer@smartlb.ai", roles = "CUSTOMER")
    @DisplayName("GET /api/v1/tenants/{tenantId}/developer/usage-logs returns paginated records")
    void getUsageLogs_ReturnsOk() throws Exception {
        doNothing().when(accessValidator).verifyTenantAccess(1L);
        when(analyticsService.getUsageLogs(eq(1L), any()))
            .thenReturn(new PageImpl<>(Collections.emptyList(), PageRequest.of(0, 20), 0));

        mockMvc.perform(get("/api/v1/tenants/1/developer/usage-logs")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content").isArray());
    }
}
