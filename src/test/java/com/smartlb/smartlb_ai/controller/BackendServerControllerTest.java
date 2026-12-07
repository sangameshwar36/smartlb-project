package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.*;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.BackendServerService;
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
    controllers = BackendServerController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {JwtAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class}
    )
)
@DisplayName("BackendServerController Tests")
class BackendServerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BackendServerService serverService;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    @Test
    @WithMockUser
    @DisplayName("POST /api/v1/tenants/1/websites/10/servers succeeds on valid input")
    void registerServer_validInput_returnsCreated() throws Exception {
        CreateBackendServerRequest request = new CreateBackendServerRequest("Node 1", "10.0.0.1", 8080, 5, true);
        BackendServerResponse response = new BackendServerResponse(
            50L, 10L, "Node 1", "10.0.0.1", 8080, 5, true, Instant.now(), Instant.now()
        );

        when(serverService.registerServer(eq(1L), eq(10L), any(CreateBackendServerRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/tenants/1/websites/10/servers")
                .with(SecurityMockMvcRequestPostProcessors.csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(50))
            .andExpect(jsonPath("$.host").value("10.0.0.1"))
            .andExpect(jsonPath("$.port").value(8080))
            .andExpect(jsonPath("$.weight").value(5));
    }

    @Test
    @WithMockUser
    @DisplayName("POST /api/v1/tenants/1/websites/10/servers rejects invalid port (e.g., 70000)")
    void registerServer_invalidPort_returnsBadRequest() throws Exception {
        CreateBackendServerRequest request = new CreateBackendServerRequest("Node 1", "10.0.0.1", 70000, 5, true);

        mockMvc.perform(post("/api/v1/tenants/1/websites/10/servers")
                .with(SecurityMockMvcRequestPostProcessors.csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser
    @DisplayName("POST /api/v1/tenants/1/websites/10/servers rejects invalid weight (e.g., 0)")
    void registerServer_invalidWeight_returnsBadRequest() throws Exception {
        CreateBackendServerRequest request = new CreateBackendServerRequest("Node 1", "10.0.0.1", 8080, 0, true);

        mockMvc.perform(post("/api/v1/tenants/1/websites/10/servers")
                .with(SecurityMockMvcRequestPostProcessors.csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser
    @DisplayName("PATCH /api/v1/tenants/1/websites/10/servers/50/status toggles enabled status")
    void updateServerStatus_returnsOk() throws Exception {
        UpdateBackendServerStatusRequest request = new UpdateBackendServerStatusRequest(false);
        BackendServerResponse response = new BackendServerResponse(
            50L, 10L, "Node 1", "10.0.0.1", 8080, 5, false, Instant.now(), Instant.now()
        );

        when(serverService.updateServerStatus(eq(1L), eq(10L), eq(50L), any(UpdateBackendServerStatusRequest.class)))
            .thenReturn(response);

        mockMvc.perform(patch("/api/v1/tenants/1/websites/10/servers/50/status")
                .with(SecurityMockMvcRequestPostProcessors.csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.enabled").value(false));
    }
}
