package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.CreateWebsiteRequest;
import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.UpdateWebsiteRequest;
import com.smartlb.smartlb_ai.dto.WebsiteResponse;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.WebsiteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(
    controllers = WebsiteController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {JwtAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class}
    )
)
@DisplayName("WebsiteController Tests")
class WebsiteControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WebsiteService websiteService;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    @Test
    @WithMockUser
    @DisplayName("POST /api/v1/tenants/1/websites returns 201 Created on valid input")
    void createWebsite_validInput_returnsCreated() throws Exception {
        CreateWebsiteRequest request = new CreateWebsiteRequest("Prod App", "prod.example.com", "Main website");
        WebsiteResponse response = new WebsiteResponse(
            10L, 1L, "Prod App", "prod.example.com", "Main website",
            WebsiteStatus.ACTIVE, 0, RoutingStrategy.ROUND_ROBIN, Instant.now(), Instant.now(),
            true, null, null
        );

        when(websiteService.createWebsite(eq(1L), any(CreateWebsiteRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/tenants/1/websites")
                .with(SecurityMockMvcRequestPostProcessors.csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(10))
            .andExpect(jsonPath("$.domain").value("prod.example.com"))
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andExpect(jsonPath("$.routingStrategy").value("ROUND_ROBIN"));
    }

    @Test
    @WithMockUser
    @DisplayName("POST /api/v1/tenants/1/websites returns 400 Bad Request on invalid domain")
    void createWebsite_invalidDomain_returnsBadRequest() throws Exception {
        CreateWebsiteRequest request = new CreateWebsiteRequest("Prod App", "http://bad-domain/path", "Invalid");

        mockMvc.perform(post("/api/v1/tenants/1/websites")
                .with(SecurityMockMvcRequestPostProcessors.csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser
    @DisplayName("GET /api/v1/tenants/1/websites returns 200 OK with paginated list")
    void getWebsites_returnsOk() throws Exception {
        WebsiteResponse response = new WebsiteResponse(
            10L, 1L, "Prod App", "prod.example.com", "Main website",
            WebsiteStatus.ACTIVE, 2, RoutingStrategy.ROUND_ROBIN, Instant.now(), Instant.now(),
            true, null, null
        );
        PageResponse<WebsiteResponse> page = new PageResponse<>(List.of(response), 0, 20, 1, 1, true);

        when(websiteService.getWebsites(eq(1L), any())).thenReturn(page);

        mockMvc.perform(get("/api/v1/tenants/1/websites"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].domain").value("prod.example.com"));
    }

    @Test
    @WithMockUser
    @DisplayName("PUT /api/v1/tenants/1/websites/10 returns 200 OK")
    void updateWebsite_returnsOk() throws Exception {
        UpdateWebsiteRequest request = new UpdateWebsiteRequest("Updated Name", "Updated desc", WebsiteStatus.INACTIVE);
        WebsiteResponse response = new WebsiteResponse(
            10L, 1L, "Updated Name", "prod.example.com", "Updated desc",
            WebsiteStatus.INACTIVE, 0, RoutingStrategy.ROUND_ROBIN, Instant.now(), Instant.now(),
            true, null, null
        );

        when(websiteService.updateWebsite(eq(1L), eq(10L), any(UpdateWebsiteRequest.class))).thenReturn(response);

        mockMvc.perform(put("/api/v1/tenants/1/websites/10")
                .with(SecurityMockMvcRequestPostProcessors.csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Updated Name"))
            .andExpect(jsonPath("$.status").value("INACTIVE"));
    }

    @Test
    @WithMockUser
    @DisplayName("DELETE /api/v1/tenants/1/websites/10 returns 204 No Content")
    void deleteWebsite_returnsNoContent() throws Exception {
        doNothing().when(websiteService).deleteWebsite(1L, 10L);

        mockMvc.perform(delete("/api/v1/tenants/1/websites/10")
                .with(SecurityMockMvcRequestPostProcessors.csrf()))
            .andExpect(status().isNoContent());
    }
}
