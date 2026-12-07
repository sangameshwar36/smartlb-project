package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.edgerule.*;
import com.smartlb.smartlb_ai.enums.EdgeRuleAction;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.security.EdgeRuleService;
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
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = EdgeRulesController.class,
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
@Import(EdgeRulesControllerTest.TestSecurityConfig.class)
@DisplayName("Phase 7.2 — EdgeRulesController REST API Tests")
class EdgeRulesControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;

    @MockitoBean private EdgeRuleService edgeRuleService;

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("GET edge-rules returns rules list for CUSTOMER role")
    void getRules_Returns200() throws Exception {
        EdgeRuleResponse r1 = EdgeRuleResponse.builder()
            .id(101L)
            .name("Block SQLi")
            .priority(1)
            .enabled(true)
            .action(EdgeRuleAction.BLOCK)
            .build();

        when(edgeRuleService.getRules(1L, 10L)).thenReturn(List.of(r1));

        mockMvc.perform(get("/api/v1/tenants/1/websites/10/edge-rules"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(101))
            .andExpect(jsonPath("$[0].name").value("Block SQLi"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST edge-rules creates rule for ADMIN role")
    void createRule_AsAdmin_Returns201() throws Exception {
        EdgeRuleResponse response = EdgeRuleResponse.builder()
            .id(102L)
            .name("Rate Limit API")
            .priority(5)
            .enabled(true)
            .action(EdgeRuleAction.RATE_LIMIT)
            .build();

        when(edgeRuleService.createRule(eq(1L), eq(10L), any(), any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/tenants/1/websites/10/edge-rules")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Rate Limit API\", \"priority\": 5, \"action\": \"RATE_LIMIT\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(102))
            .andExpect(jsonPath("$.name").value("Rate Limit API"));
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("POST edge-rules is forbidden for plain USER role without CUSTOMER/ADMIN")
    void createRule_AsUser_Returns403() throws Exception {
        mockMvc.perform(post("/api/v1/tenants/1/websites/10/edge-rules")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Test Rule\"}"))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("POST test-evaluate runs dry-run simulation successfully")
    void testEvaluate_Returns200() throws Exception {
        DryRunSimulationResponse simRes = DryRunSimulationResponse.builder()
            .matched(true)
            .matchedRuleId(101L)
            .matchedRuleName("Block Bad Scrapers")
            .action(EdgeRuleAction.BLOCK)
            .botScore(85)
            .botRiskLevel("HIGH")
            .build();

        when(edgeRuleService.simulateDryRun(eq(10L), any())).thenReturn(simRes);

        mockMvc.perform(post("/api/v1/tenants/1/websites/10/edge-rules/test-evaluate")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"method\": \"GET\", \"path\": \"/api/data\", \"userAgent\": \"curl/7.88\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.matched").value(true))
            .andExpect(jsonPath("$.matchedRuleName").value("Block Bad Scrapers"))
            .andExpect(jsonPath("$.botScore").value(85));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    @DisplayName("GET bot-stats returns bot mitigation telemetry")
    void getBotStats_Returns200() throws Exception {
        BotStatsResponse stats = BotStatsResponse.builder()
            .totalEvaluatedRequests(1000L)
            .blockedBotRequests(45L)
            .botTrafficPercentage(4.5)
            .topDetectedBotSignatures(Map.of("curl", 30L))
            .build();

        when(edgeRuleService.getBotStats(1L, 10L)).thenReturn(stats);

        mockMvc.perform(get("/api/v1/tenants/1/websites/10/edge-rules/bot-stats"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalEvaluatedRequests").value(1000))
            .andExpect(jsonPath("$.blockedBotRequests").value(45))
            .andExpect(jsonPath("$.botTrafficPercentage").value(4.5));
    }
}
