package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.multicloud.*;
import com.smartlb.smartlb_ai.enums.EdgeAgentStatus;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.multicloud.HybridEdgeAgentService;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = HybridEdgeAgentController.class,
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
@ActiveProfiles("test")
@Import(HybridEdgeAgentControllerTest.TestSecurityConfig.class)
@DisplayName("HybridEdgeAgentController WebMvc Tests")
class HybridEdgeAgentControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private HybridEdgeAgentService edgeAgentService;

    @MockitoBean
    private TenantAccessValidator tenantAccessValidator;

    @Test
    @WithMockUser(username = "admin@acme.com", roles = {"ADMIN"})
    @DisplayName("GET /api/v1/tenants/1/edge-agents returns fleet summary")
    void testGetFleetSummary() throws Exception {
        MultiCloudFleetSummaryDto dto = new MultiCloudFleetSummaryDto(
            List.of(
                new EdgeAgentSummaryDto(
                    1L, "slb-ag-01", "dc1-agent", "us-east-dc1",
                    EdgeAgentStatus.ONLINE, 15.0, 40.0, 3,
                    Instant.now(), Instant.now()
                )
            ),
            Map.of("AWS", Map.of("status", "HEALTHY")),
            1, 0, 0
        );

        when(edgeAgentService.getFleetSummary(1L)).thenReturn(dto);

        mockMvc.perform(get("/api/v1/tenants/1/edge-agents"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalAgentsOnline").value(1))
            .andExpect(jsonPath("$.edgeAgents[0].agentIdentifier").value("slb-ag-01"));
    }

    @Test
    @WithMockUser(username = "admin@acme.com", roles = {"ADMIN"})
    @DisplayName("POST /api/v1/tenants/1/edge-agents/register returns CREATED with raw token")
    void testRegisterAgent() throws Exception {
        EdgeAgentRegistrationRequest request = new EdgeAgentRegistrationRequest(
            "new-onprem-agent", "datacenter-west"
        );

        EdgeAgentRegistrationResponse response = new EdgeAgentRegistrationResponse(
            "slb-ag-new", "new-onprem-agent", "datacenter-west",
            EdgeAgentStatus.ONLINE, "slb_agent_secret_token",
            "./scripts/smartlb-edge-agent --token slb_agent_secret_token"
        );

        when(edgeAgentService.registerAgent(eq(1L), any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/tenants/1/edge-agents/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.agentIdentifier").value("slb-ag-new"))
            .andExpect(jsonPath("$.rawToken").value("slb_agent_secret_token"));
    }

    @Test
    @DisplayName("POST /api/v1/tenants/1/edge-agents/heartbeat accepts agent token in header")
    void testProcessHeartbeat() throws Exception {
        EdgeAgentHeartbeatRequest request = new EdgeAgentHeartbeatRequest(
            "slb-ag-01", "us-east-dc1", 20.0, 45.0, List.of()
        );

        EdgeAgentHeartbeatResponse response = new EdgeAgentHeartbeatResponse(
            "slb-ag-01", EdgeAgentStatus.ONLINE, Instant.now(), 15
        );

        when(edgeAgentService.processHeartbeat(eq(1L), eq("slb_agent_valid_token"), any()))
            .thenReturn(response);

        mockMvc.perform(post("/api/v1/tenants/1/edge-agents/heartbeat")
                .with(csrf())
                .header("X-Agent-Token", "slb_agent_valid_token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ONLINE"))
            .andExpect(jsonPath("$.nextHeartbeatIntervalSec").value(15));
    }

    @Test
    @WithMockUser(username = "admin@acme.com", roles = {"ADMIN"})
    @DisplayName("POST /api/v1/tenants/1/edge-agents/{agentId}/revoke returns NO_CONTENT")
    void testRevokeAgent() throws Exception {
        mockMvc.perform(post("/api/v1/tenants/1/edge-agents/slb-ag-revoke/revoke")
                .with(csrf()))
            .andExpect(status().isNoContent());

        verify(edgeAgentService).revokeAgent(1L, "slb-ag-revoke");
    }
}
