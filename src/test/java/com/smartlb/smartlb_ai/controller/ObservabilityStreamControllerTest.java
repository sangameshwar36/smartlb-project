package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.observability.stream.TraceReplayRequest;
import com.smartlb.smartlb_ai.dto.observability.stream.TraceReplayResult;
import com.smartlb.smartlb_ai.dto.observability.stream.TraceWaterfallDto;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.observability.RealTimeLogStreamService;
import com.smartlb.smartlb_ai.service.observability.TraceReplayService;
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
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = ObservabilityStreamController.class,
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
@Import(ObservabilityStreamControllerTest.TestSecurityConfig.class)
@DisplayName("Phase 9 — ObservabilityStreamController REST API Tests")
class ObservabilityStreamControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private RealTimeLogStreamService logStreamService;
    @MockitoBean private TraceReplayService traceReplayService;
    @MockitoBean private TenantAccessValidator tenantAccessValidator;

    @Test
    @WithMockUser(username = "dev@smartlb.ai", roles = {"CUSTOMER"})
    @DisplayName("GET /api/v1/tenants/{tenantId}/observability/logs/stream - returns SSE emitter")
    void testStreamLogs() throws Exception {
        when(logStreamService.subscribe(eq(1L), any(), any(), any(), eq(50)))
            .thenReturn(new SseEmitter());

        mockMvc.perform(get("/api/v1/tenants/1/observability/logs/stream")
                .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk());

        verify(tenantAccessValidator).verifyTenantAccess(1L);
    }

    @Test
    @WithMockUser(username = "dev@smartlb.ai", roles = {"CUSTOMER"})
    @DisplayName("GET /api/v1/tenants/{tenantId}/observability/traces/{traceId}/waterfall - returns waterfall DTO")
    void testGetTraceWaterfall() throws Exception {
        TraceWaterfallDto mockWaterfall = TraceWaterfallDto.builder()
            .traceId("trace-wf-100")
            .tenantId(1L)
            .domain("api.smartlb.ai")
            .totalDurationMs(150)
            .statusCode(200)
            .success(true)
            .hops(List.of())
            .bottleneckHop("Upstream Backend Proxy")
            .build();

        when(traceReplayService.buildWaterfall("trace-wf-100", 1L)).thenReturn(mockWaterfall);

        mockMvc.perform(get("/api/v1/tenants/1/observability/traces/trace-wf-100/waterfall"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.traceId").value("trace-wf-100"))
            .andExpect(jsonPath("$.bottleneckHop").value("Upstream Backend Proxy"));

        verify(tenantAccessValidator).verifyTenantAccess(1L);
    }

    @Test
    @WithMockUser(username = "dev@smartlb.ai", roles = {"CUSTOMER"})
    @DisplayName("POST /api/v1/tenants/{tenantId}/observability/traces/{traceId}/replay - executes what-if replay")
    void testReplayTrace() throws Exception {
        TraceReplayResult mockResult = TraceReplayResult.builder()
            .traceId("trace-rep-200")
            .tenantId(1L)
            .replayedAt(Instant.now())
            .originalAction("FORWARD_UPSTREAM")
            .replayedAction("BLOCKED")
            .replayedStatusCode(403)
            .verdict("POLICY_BLOCKED")
            .diffSummary("Request is now BLOCKED at edge")
            .build();

        when(traceReplayService.replayTrace(eq("trace-rep-200"), eq(1L), any()))
            .thenReturn(mockResult);

        mockMvc.perform(post("/api/v1/tenants/1/observability/traces/trace-rep-200/replay")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TraceReplayRequest())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.traceId").value("trace-rep-200"))
            .andExpect(jsonPath("$.verdict").value("POLICY_BLOCKED"))
            .andExpect(jsonPath("$.replayedStatusCode").value(403));

        verify(tenantAccessValidator).verifyTenantAccess(1L);
    }
}
