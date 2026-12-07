package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.protocol.StreamingProtocolConfigDto;
import com.smartlb.smartlb_ai.dto.protocol.StreamingProtocolStatsDto;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.protocol.StreamingProtocolService;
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

import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = StreamingProtocolController.class,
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
@Import(StreamingProtocolControllerTest.TestSecurityConfig.class)
@DisplayName("Phase 7.3 — StreamingProtocolController REST API Tests")
class StreamingProtocolControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;

    @MockitoBean private StreamingProtocolService streamingProtocolService;

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("GET protocols/stats returns streaming telemetry for CUSTOMER role")
    void getStats_Returns200() throws Exception {
        StreamingProtocolStatsDto stats = StreamingProtocolStatsDto.builder()
            .activeWebSocketTunnels(12)
            .activeSseStreams(4)
            .activeGrpcStreams(2)
            .totalActiveStreams(18)
            .totalBytesUpstream(1048576L)
            .totalBytesDownstream(5242880L)
            .protocolUpgradeRejections(1)
            .activeStreamsByBackend(Map.of("backend-1", 10, "backend-2", 8))
            .build();

        when(streamingProtocolService.getProtocolStats(1L, 10L)).thenReturn(stats);

        mockMvc.perform(get("/api/v1/tenants/1/websites/10/protocols/stats"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.activeWebSocketTunnels").value(12))
            .andExpect(jsonPath("$.activeSseStreams").value(4))
            .andExpect(jsonPath("$.totalActiveStreams").value(18));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("GET protocols/config returns protocol configuration")
    void getConfig_Returns200() throws Exception {
        StreamingProtocolConfigDto config = StreamingProtocolConfigDto.builder()
            .allowWebSockets(true)
            .allowSseStreaming(true)
            .allowGrpcHttp2(false)
            .maxConcurrentStreamsPerTenant(500)
            .streamIdleTimeoutSeconds(120)
            .build();

        when(streamingProtocolService.getProtocolConfig(1L, 10L)).thenReturn(config);

        mockMvc.perform(get("/api/v1/tenants/1/websites/10/protocols/config"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.allowWebSockets").value(true))
            .andExpect(jsonPath("$.allowGrpcHttp2").value(false))
            .andExpect(jsonPath("$.streamIdleTimeoutSeconds").value(120));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("PUT protocols/config updates configuration for ADMIN role")
    void updateConfig_AsAdmin_Returns200() throws Exception {
        StreamingProtocolConfigDto updated = StreamingProtocolConfigDto.builder()
            .allowWebSockets(true)
            .allowSseStreaming(true)
            .allowGrpcHttp2(true)
            .maxConcurrentStreamsPerTenant(2000)
            .streamIdleTimeoutSeconds(600)
            .build();

        when(streamingProtocolService.updateProtocolConfig(eq(1L), eq(10L), any(), any()))
            .thenReturn(updated);

        mockMvc.perform(put("/api/v1/tenants/1/websites/10/protocols/config")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"allowWebSockets\":true,\"allowSseStreaming\":true,\"allowGrpcHttp2\":true,\"maxConcurrentStreamsPerTenant\":2000,\"streamIdleTimeoutSeconds\":600}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.maxConcurrentStreamsPerTenant").value(2000))
            .andExpect(jsonPath("$.streamIdleTimeoutSeconds").value(600));
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("PUT protocols/config is forbidden for plain USER role without CUSTOMER/ADMIN")
    void updateConfig_AsUser_Returns403() throws Exception {
        mockMvc.perform(put("/api/v1/tenants/1/websites/10/protocols/config")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"allowWebSockets\":false}"))
            .andExpect(status().isForbidden());
    }
}
