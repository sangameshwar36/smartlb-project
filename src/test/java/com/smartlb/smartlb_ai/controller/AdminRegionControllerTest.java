package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.region.CreateRegionRequest;
import com.smartlb.smartlb_ai.dto.region.RegionResponse;
import com.smartlb.smartlb_ai.enums.RegionStatus;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.region.RegionHealthService;
import com.smartlb.smartlb_ai.service.region.RegionManagementService;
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

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = AdminRegionController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {JwtAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class}
    )
)
@Import(AdminRegionControllerTest.TestSecurityConfig.class)
@DisplayName("AdminRegionController Security & Authorization Tests")
class AdminRegionControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {
    }

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private RegionManagementService regionManagementService;

    @MockitoBean
    private RegionHealthService regionHealthService;

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /api/v1/admin/regions returns 200 for ADMIN")
    void testListRegionsAdmin() throws Exception {
        RegionResponse r = RegionResponse.builder()
            .id(1L)
            .regionId("us-east-1")
            .name("US East")
            .status(RegionStatus.ACTIVE)
            .build();

        when(regionManagementService.listRegions()).thenReturn(List.of(r));

        mockMvc.perform(get("/api/v1/admin/regions"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].regionId").value("us-east-1"));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("GET /api/v1/admin/regions rejects CUSTOMER with 403 Forbidden")
    void testListRegionsCustomerForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/admin/regions"))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /api/v1/admin/regions creates region and returns 201 Created")
    void testCreateRegionAdmin() throws Exception {
        CreateRegionRequest req = CreateRegionRequest.builder()
            .regionId("sa-east-1")
            .name("South America (Sao Paulo)")
            .geographicLocation("South America")
            .publicEntryPoint("https://sa-east.smartlb.net")
            .managementEndpoint("http://backend-sa:8080")
            .maxRpsCapacity(3000.0)
            .build();

        RegionResponse resp = RegionResponse.builder()
            .id(20L)
            .regionId("sa-east-1")
            .name("South America (Sao Paulo)")
            .status(RegionStatus.ACTIVE)
            .build();

        when(regionManagementService.createRegion(any(CreateRegionRequest.class))).thenReturn(resp);

        mockMvc.perform(post("/api/v1/admin/regions")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(20))
            .andExpect(jsonPath("$.regionId").value("sa-east-1"));
    }
}

