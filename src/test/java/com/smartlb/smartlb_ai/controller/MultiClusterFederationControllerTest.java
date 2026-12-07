package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.federation.*;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.federation.MultiClusterFederationService;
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
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = MultiClusterFederationController.class,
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
@Import(MultiClusterFederationControllerTest.TestSecurityConfig.class)
@DisplayName("Phase 8 — MultiClusterFederationController REST API Tests")
class MultiClusterFederationControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private MultiClusterFederationService federationService;

    @Test
    @DisplayName("POST /api/v1/federation/sync - processes peer sync with HMAC signature header")
    void testProcessPeerSync() throws Exception {
        FederationSyncPayload payload = FederationSyncPayload.builder()
            .sourceClusterId("eu-central-1")
            .timestamp(Instant.now().getEpochSecond())
            .vectorClock(Map.of("eu-central-1", 12L))
            .build();

        FederationSyncResponse mockResponse = FederationSyncResponse.builder()
            .acknowledged(true)
            .targetClusterId("us-east-1")
            .processedAt(Instant.now())
            .syncedVectorClock(Map.of("us-east-1", 5L, "eu-central-1", 12L))
            .replicationLagMs(25)
            .build();

        when(federationService.processPeerSync(any(), any())).thenReturn(mockResponse);

        mockMvc.perform(post("/api/v1/federation/sync")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-SmartLB-Signature", "t=1700000000,v1=test_sig")
                .content(objectMapper.writeValueAsString(payload)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.acknowledged").value(true))
            .andExpect(jsonPath("$.targetClusterId").value("us-east-1"))
            .andExpect(jsonPath("$.replicationLagMs").value(25));
    }

    @Test
    @WithMockUser(username = "admin@smartlb.ai", roles = {"ADMIN"})
    @DisplayName("GET /api/v1/federation/topology - returns mesh cluster topology and CRDT metrics")
    void testGetTopology() throws Exception {
        ClusterTopologyResponse mockTopology = ClusterTopologyResponse.builder()
            .localClusterId("us-east-1")
            .localRegionName("US East (N. Virginia)")
            .timestamp(Instant.now())
            .peers(List.of(
                ClusterPeer.builder()
                    .clusterId("us-east-1")
                    .regionName("US East (N. Virginia)")
                    .status(ClusterPeerStatus.HEALTHY)
                    .activeTrafficSharePercent(50.0)
                    .build(),
                ClusterPeer.builder()
                    .clusterId("eu-central-1")
                    .regionName("Europe (Frankfurt)")
                    .status(ClusterPeerStatus.HEALTHY)
                    .activeTrafficSharePercent(50.0)
                    .build()
            ))
            .globalTrafficAllocation(Map.of("us-east-1", 50.0, "eu-central-1", 50.0))
            .build();

        when(federationService.getTopology()).thenReturn(mockTopology);

        mockMvc.perform(get("/api/v1/federation/topology"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.localClusterId").value("us-east-1"))
            .andExpect(jsonPath("$.peers.length()").value(2))
            .andExpect(jsonPath("$.globalTrafficAllocation['us-east-1']").value(50.0));
    }

    @Test
    @WithMockUser(username = "admin@smartlb.ai", roles = {"ADMIN"})
    @DisplayName("POST /api/v1/federation/clusters/{clusterId}/evacuate - drains traffic from region")
    void testEvacuateCluster() throws Exception {
        EvacuationRequest req = EvacuationRequest.builder()
            .reason("Regional power maintenance")
            .drainSeconds(60)
            .build();

        when(federationService.evacuateCluster(eq("eu-central-1"), any()))
            .thenReturn(Map.of("us-east-1", 60.0, "ap-south-1", 40.0, "eu-central-1", 0.0));

        mockMvc.perform(post("/api/v1/federation/clusters/eu-central-1/evacuate")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("EVACUATED"))
            .andExpect(jsonPath("$.clusterId").value("eu-central-1"))
            .andExpect(jsonPath("$.globalTrafficAllocation['eu-central-1']").value(0.0));
    }
}
