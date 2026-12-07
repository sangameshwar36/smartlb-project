package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.ml.MlEvaluationMetricsDto;
import com.smartlb.smartlb_ai.dto.ml.MlModelDriftResponse;
import com.smartlb.smartlb_ai.dto.ml.MlModelMetadataDto;
import com.smartlb.smartlb_ai.dto.ml.MlModelRegistryResponse;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.ml.ModelEvaluationService;
import com.smartlb.smartlb_ai.service.ml.WorkloadPredictionClient;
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
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = MlOpsController.class,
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
@Import(MlOpsControllerTest.TestSecurityConfig.class)
@DisplayName("Phase 7.1 — MlOpsController REST API Tests")
class MlOpsControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {}

    @Autowired private MockMvc mockMvc;

    @MockitoBean private ModelEvaluationService evaluationService;
    @MockitoBean private WorkloadPredictionClient predictionClient;

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("GET /api/v1/mlops/models returns registered models for USER role")
    void getModels_Returns200() throws Exception {
        MlModelRegistryResponse response = MlModelRegistryResponse.builder()
            .activeModelId("v1-arima-baseline")
            .shadowModelId("v2-rf-ensemble")
            .models(List.of(
                MlModelMetadataDto.builder()
                    .modelId("v1-arima-baseline")
                    .status("ACTIVE")
                    .algorithm("MovingAverageBaseline")
                    .version("1.0.0")
                    .build(),
                MlModelMetadataDto.builder()
                    .modelId("v2-rf-ensemble")
                    .status("SHADOW")
                    .algorithm("RandomForestRegressorEnsemble")
                    .version("2.0.0")
                    .build()
            ))
            .build();

        when(predictionClient.getModelRegistry()).thenReturn(Optional.of(response));

        mockMvc.perform(get("/api/v1/mlops/models"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.activeModelId").value("v1-arima-baseline"))
            .andExpect(jsonPath("$.shadowModelId").value("v2-rf-ensemble"))
            .andExpect(jsonPath("$.models[0].modelId").value("v1-arima-baseline"));
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("GET /api/v1/mlops/drift returns concept drift telemetry")
    void getDrift_Returns200() throws Exception {
        MlModelDriftResponse response = MlModelDriftResponse.builder()
            .driftDetected(false)
            .status("HEALTHY")
            .currentMae(1.45)
            .thresholdMae(3.50)
            .sampleCount(30)
            .build();

        when(predictionClient.getDriftStatus()).thenReturn(Optional.of(response));

        mockMvc.perform(get("/api/v1/mlops/drift"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.driftDetected").value(false))
            .andExpect(jsonPath("$.status").value("HEALTHY"))
            .andExpect(jsonPath("$.currentMae").value(1.45));
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("GET /api/v1/mlops/evaluation returns live Active vs Shadow evaluation metrics")
    void getEvaluation_Returns200() throws Exception {
        MlEvaluationMetricsDto metrics = MlEvaluationMetricsDto.builder()
            .activeModelVersion("v1-arima-baseline")
            .shadowModelVersion("v2-rf-ensemble")
            .activeMae(2.1)
            .shadowMae(1.4)
            .maeDeltaPercent(33.3)
            .activeSampleCount(25)
            .shadowSampleCount(25)
            .shadowEligibleForPromotion(true)
            .build();

        when(evaluationService.getEvaluationMetrics()).thenReturn(metrics);

        mockMvc.perform(get("/api/v1/mlops/evaluation"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.activeModelVersion").value("v1-arima-baseline"))
            .andExpect(jsonPath("$.shadowModelVersion").value("v2-rf-ensemble"))
            .andExpect(jsonPath("$.maeDeltaPercent").value(33.3))
            .andExpect(jsonPath("$.shadowEligibleForPromotion").value(true));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /api/v1/mlops/retrain succeeds for ADMIN role")
    void retrain_AsAdmin_Returns200() throws Exception {
        when(evaluationService.triggerRetraining(any(), any(), any())).thenReturn(true);

        mockMvc.perform(post("/api/v1/mlops/retrain")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"algorithm\": \"OnlineAdaptiveRegressor\", \"trainingWindow\": \"sliding-buffer\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("RETRAINING_INITIATED"))
            .andExpect(jsonPath("$.registeredStatus").value("SHADOW"));
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("POST /api/v1/mlops/retrain is forbidden for USER role without ADMIN")
    void retrain_AsUser_Returns403() throws Exception {
        mockMvc.perform(post("/api/v1/mlops/retrain")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /api/v1/mlops/promote succeeds for ADMIN role")
    void promote_AsAdmin_Returns200() throws Exception {
        when(evaluationService.promoteShadowModel(any(), any())).thenReturn(true);

        mockMvc.perform(post("/api/v1/mlops/promote")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"modelId\": \"v2-rf-ensemble\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PROMOTED_TO_ACTIVE"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /api/v1/mlops/rollback succeeds for ADMIN role")
    void rollback_AsAdmin_Returns200() throws Exception {
        when(evaluationService.rollbackModel(any(), any())).thenReturn(true);

        mockMvc.perform(post("/api/v1/mlops/rollback")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"modelId\": \"v1-arima-baseline\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ROLLED_BACK_TO_ACTIVE"));
    }
}
