package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.PageResponse;
import com.smartlb.smartlb_ai.dto.scaling.*;
import com.smartlb.smartlb_ai.enums.ScalingDecisionType;
import com.smartlb.smartlb_ai.enums.ScalingOperationStatus;
import com.smartlb.smartlb_ai.enums.ScalingTriggerType;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.scaling.ScalingPolicyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(
    controllers = ScalingController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {JwtAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class}
    )
)
@DisplayName("ScalingController REST Tests")
class ScalingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ScalingPolicyService scalingPolicyService;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    @Test
    @WithMockUser
    @DisplayName("GET /api/v1/tenants/1/websites/10/scaling returns scaling policy")
    void testGetPolicy() throws Exception {
        ScalingPolicyResponse response = new ScalingPolicyResponse(
            1L, 10L, 2, 6, 2, 20.0, 5.0, 180, 300, 15.0, 250.0, 5, true, true, 2, 1, null, null, Instant.now()
        );
        when(scalingPolicyService.getPolicy(1L, 10L)).thenReturn(response);

        mockMvc.perform(get("/api/v1/tenants/1/websites/10/scaling")
                .with(SecurityMockMvcRequestPostProcessors.csrf()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.websiteId").value(10))
            .andExpect(jsonPath("$.minReplicas").value(2))
            .andExpect(jsonPath("$.maxReplicas").value(6));
    }

    @Test
    @WithMockUser
    @DisplayName("PUT /api/v1/tenants/1/websites/10/scaling updates scaling policy")
    void testUpdatePolicy() throws Exception {
        ScalingPolicyRequest request = new ScalingPolicyRequest(
            2, 8, 3, 25.0, 6.0, 120, 240, 15.0, 200.0, 5, true, true, 2, 1
        );
        ScalingPolicyResponse response = new ScalingPolicyResponse(
            1L, 10L, 2, 8, 3, 25.0, 6.0, 120, 240, 15.0, 200.0, 5, true, true, 2, 1, null, null, Instant.now()
        );
        when(scalingPolicyService.updatePolicy(eq(1L), eq(10L), any(ScalingPolicyRequest.class))).thenReturn(response);

        mockMvc.perform(put("/api/v1/tenants/1/websites/10/scaling")
                .with(SecurityMockMvcRequestPostProcessors.csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.maxReplicas").value(8))
            .andExpect(jsonPath("$.scaleUpThresholdRps").value(25.0));
    }

    @Test
    @WithMockUser
    @DisplayName("GET /api/v1/tenants/1/websites/10/scaling/status returns scaling status")
    void testGetStatus() throws Exception {
        ScalingStatusResponse status = new ScalingStatusResponse(
            10L, 3, 3, 3, 1, 5, ScalingDecisionType.NO_ACTION, "Steady-state", ScalingOperationStatus.SUCCEEDED, Instant.now()
        );
        when(scalingPolicyService.getStatus(1L, 10L)).thenReturn(status);

        mockMvc.perform(get("/api/v1/tenants/1/websites/10/scaling/status")
                .with(SecurityMockMvcRequestPostProcessors.csrf()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.websiteId").value(10))
            .andExpect(jsonPath("$.healthyReplicas").value(3))
            .andExpect(jsonPath("$.latestDecisionType").value("NO_ACTION"));
    }

    @Test
    @WithMockUser
    @DisplayName("GET /api/v1/tenants/1/websites/10/scaling/history returns paginated events")
    void testGetHistory() throws Exception {
        ScalingEventResponse event = new ScalingEventResponse(
            1L, 1L, 10L, 2, 4, 4, ScalingTriggerType.PREDICTIVE, "Surge forecast",
            ScalingOperationStatus.SUCCEEDED, null, Instant.now(), Instant.now()
        );
        when(scalingPolicyService.getHistory(eq(1L), eq(10L), any()))
            .thenReturn(PageResponse.of(new PageImpl<>(List.of(event), PageRequest.of(0, 10), 1)));

        mockMvc.perform(get("/api/v1/tenants/1/websites/10/scaling/history")
                .with(SecurityMockMvcRequestPostProcessors.csrf()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].triggerType").value("PREDICTIVE"))
            .andExpect(jsonPath("$.content[0].finalReplicas").value(4));
    }

    @Test
    @WithMockUser
    @DisplayName("POST /api/v1/tenants/1/websites/10/scaling/evaluate triggers evaluation")
    void testTriggerEvaluation() throws Exception {
        ScalingExecutionResult result = new ScalingExecutionResult(
            10L,
            ScalingDecision.noAction(2, "Steady-state"),
            ScalingOperationStatus.SUCCEEDED,
            2, 2, "Evaluated", Instant.now()
        );
        when(scalingPolicyService.triggerEvaluation(1L, 10L)).thenReturn(result);

        mockMvc.perform(post("/api/v1/tenants/1/websites/10/scaling/evaluate")
                .with(SecurityMockMvcRequestPostProcessors.csrf()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.websiteId").value(10))
            .andExpect(jsonPath("$.status").value("SUCCEEDED"));
    }
}
