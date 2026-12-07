package com.smartlb.smartlb_ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.dr.*;
import com.smartlb.smartlb_ai.dto.gtm.FailoverEventResponse;
import com.smartlb.smartlb_ai.enums.*;
import com.smartlb.smartlb_ai.security.ApiKeyAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtAuthenticationEntryPoint;
import com.smartlb.smartlb_ai.security.JwtAuthenticationFilter;
import com.smartlb.smartlb_ai.security.JwtTokenProvider;
import com.smartlb.smartlb_ai.service.dr.BackupRestoreService;
import com.smartlb.smartlb_ai.service.dr.DisasterRecoveryService;
import com.smartlb.smartlb_ai.service.dr.EnterpriseFailoverOrchestrator;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = DisasterRecoveryController.class, excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = {
        JwtAuthenticationFilter.class, ApiKeyAuthenticationFilter.class, JwtTokenProvider.class, JwtAuthenticationEntryPoint.class }))
@Import(DisasterRecoveryControllerTest.TestSecurityConfig.class)
@DisplayName("DisasterRecoveryController REST API Tests")
class DisasterRecoveryControllerTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {
    }

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private DisasterRecoveryService disasterRecoveryService;
    @MockitoBean private BackupRestoreService backupRestoreService;
    @MockitoBean private EnterpriseFailoverOrchestrator failoverOrchestrator;

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /api/v1/dr/posture returns HA and resilience overview")
    void testGetPosture() throws Exception {
        InfrastructurePostureOverviewResponse overview = InfrastructurePostureOverviewResponse.builder()
                .activeReplicasCount(2)
                .totalDeploymentRegions(3)
                .healthyRegionsCount(3)
                .totalCompletedBackups(12)
                .verifiedBackupsCount(10)
                .averageMeasuredRtoSeconds(24.5)
                .averageMeasuredRpoSeconds(5.2)
                .primaryRegionId("us-east-1")
                .databaseStatus("HEALTHY (HA Primary/Standby)")
                .distributedStateStoreStatus("ACTIVE")
                .clusterNodesStatus(Map.of("backend-1", "HEALTHY"))
                .activeResilienceNotices(List.of("Dual backend replicas active"))
                .build();

        when(disasterRecoveryService.getInfrastructurePosture()).thenReturn(overview);

        mockMvc.perform(get("/api/v1/dr/posture"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeReplicasCount").value(2))
                .andExpect(jsonPath("$.primaryRegionId").value("us-east-1"))
                .andExpect(jsonPath("$.verifiedBackupsCount").value(10));
    }

    @Test
    @WithMockUser(roles = "ADMIN", username = "admin@platform.com")
    @DisplayName("POST /api/v1/dr/drills executes disaster recovery simulation")
    void testTriggerDrill() throws Exception {
        TriggerDrillRequest req = new TriggerDrillRequest(DisasterScenarioType.APPLICATION_CLUSTER_CRASH, "Routine test");
        DisasterRecoveryDrillResponse res = DisasterRecoveryDrillResponse.builder()
                .drillUuid("drill_123456")
                .scenarioType(DisasterScenarioType.APPLICATION_CLUSTER_CRASH)
                .status(DrillStatus.COMPLETED_SUCCESS)
                .initiatedBy("admin@platform.com")
                .targetRtoSeconds(45)
                .targetRpoSeconds(0)
                .measuredRtoSeconds(18L)
                .measuredRpoSeconds(0L)
                .rtoMet(true)
                .rpoMet(true)
                .build();

        when(disasterRecoveryService.executeDrill(any(TriggerDrillRequest.class), anyString()))
                .thenReturn(res);

        mockMvc.perform(post("/api/v1/dr/drills")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.drillUuid").value("drill_123456"))
                .andExpect(jsonPath("$.status").value("COMPLETED_SUCCESS"))
                .andExpect(jsonPath("$.rtoMet").value(true));
    }

    @Test
    @WithMockUser(roles = "ADMIN", username = "admin@platform.com")
    @DisplayName("POST /api/v1/dr/backups creates database backup record")
    void testCreateBackup() throws Exception {
        CreateBackupRequest req = new CreateBackupRequest("test-manual-snapshot", BackupType.FULL_DATABASE, 30);
        DatabaseBackupResponse res = DatabaseBackupResponse.builder()
                .backupUuid("bkp_999888")
                .backupName("test-manual-snapshot")
                .backupType(BackupType.FULL_DATABASE)
                .storageUri("s3://smartlb-backups-encrypted/test.sql.gz")
                .sizeBytes(25000000L)
                .checksumSha256("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
                .encryptionAlgorithm("AES-256-GCM")
                .status(BackupStatus.COMPLETED)
                .retentionDays(30)
                .createdAt(Instant.now())
                .build();

        when(backupRestoreService.createBackup(any(), anyString()))
                .thenReturn(res);

        mockMvc.perform(post("/api/v1/dr/backups")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.backupUuid").value("bkp_999888"))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }
}
