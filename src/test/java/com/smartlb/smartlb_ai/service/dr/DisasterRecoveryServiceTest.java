package com.smartlb.smartlb_ai.service.dr;

import com.smartlb.smartlb_ai.dto.dr.*;
import com.smartlb.smartlb_ai.entity.DeploymentRegion;
import com.smartlb.smartlb_ai.entity.DisasterRecoveryDrill;
import com.smartlb.smartlb_ai.entity.DisasterScenario;
import com.smartlb.smartlb_ai.enums.DisasterScenarioType;
import com.smartlb.smartlb_ai.enums.DrillStatus;
import com.smartlb.smartlb_ai.enums.RegionStatus;
import com.smartlb.smartlb_ai.enums.ThreatSeverity;
import com.smartlb.smartlb_ai.repository.DatabaseBackupRecordRepository;
import com.smartlb.smartlb_ai.repository.DeploymentRegionRepository;
import com.smartlb.smartlb_ai.repository.DisasterRecoveryDrillRepository;
import com.smartlb.smartlb_ai.repository.DisasterScenarioRepository;
import com.smartlb.smartlb_ai.service.region.DistributedCoordinationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Disaster Recovery Service & Drill Execution Tests")
class DisasterRecoveryServiceTest {

    @Mock private DisasterScenarioRepository scenarioRepository;
    @Mock private DisasterRecoveryDrillRepository drillRepository;
    @Mock private DatabaseBackupRecordRepository backupRepository;
    @Mock private DeploymentRegionRepository regionRepository;
    @Mock private DistributedCoordinationService coordinationService;

    @InjectMocks
    private DisasterRecoveryService drService;

    private DisasterScenario testScenario;

    @BeforeEach
    void setUp() {
        testScenario = DisasterScenario.builder()
                .id(1L)
                .scenarioCode("DR-SCENARIO-001")
                .title("Application Pod & Cluster Crash")
                .scenarioType(DisasterScenarioType.APPLICATION_CLUSTER_CRASH)
                .severity(ThreatSeverity.HIGH)
                .targetRtoSeconds(45L)
                .targetRpoSeconds(0L)
                .active(true)
                .build();
    }

    @Test
    @DisplayName("Should execute DR drill successfully when RTO and RPO targets are satisfied")
    void testExecuteDrillSuccess() {
        when(scenarioRepository.findByScenarioTypeAndActiveTrue(DisasterScenarioType.APPLICATION_CLUSTER_CRASH))
                .thenReturn(Optional.of(testScenario));
        when(coordinationService.tryAcquireLock(anyString(), anyString(), any(Duration.class)))
                .thenReturn(true);
        when(drillRepository.save(any(DisasterRecoveryDrill.class))).thenAnswer(i -> i.getArgument(0));

        TriggerDrillRequest request = new TriggerDrillRequest(DisasterScenarioType.APPLICATION_CLUSTER_CRASH, "Routine audit drill");
        DisasterRecoveryDrillResponse response = drService.executeDrill(request, "lead-sre@company.com");

        assertThat(response).isNotNull();
        assertThat(response.drillUuid()).startsWith("drill_");
        assertThat(response.status()).isEqualTo(DrillStatus.COMPLETED_SUCCESS);
        assertThat(response.rtoMet()).isTrue();
        assertThat(response.rpoMet()).isTrue();
        assertThat(response.measuredRtoSeconds()).isLessThanOrEqualTo(45L);
        verify(coordinationService).releaseLock(anyString(), anyString());
    }

    @Test
    @DisplayName("Should return failed drill when conflicting drill lock is active")
    void testExecuteDrillConflict() {
        when(scenarioRepository.findByScenarioTypeAndActiveTrue(DisasterScenarioType.APPLICATION_CLUSTER_CRASH))
                .thenReturn(Optional.of(testScenario));
        when(coordinationService.tryAcquireLock(anyString(), anyString(), any(Duration.class)))
                .thenReturn(false); // Lock held by another node!
        when(drillRepository.save(any(DisasterRecoveryDrill.class))).thenAnswer(i -> i.getArgument(0));

        TriggerDrillRequest request = new TriggerDrillRequest(DisasterScenarioType.APPLICATION_CLUSTER_CRASH, "Conflicting test");
        DisasterRecoveryDrillResponse response = drService.executeDrill(request, "sec-admin@company.com");

        assertThat(response).isNotNull();
        assertThat(response.status()).isEqualTo(DrillStatus.FAILED);
        assertThat(response.verificationNotes()).contains("Conflicting drill in progress");
    }

    @Test
    @DisplayName("Should compute accurate infrastructure posture overview")
    void testGetInfrastructurePosture() {
        DeploymentRegion region = DeploymentRegion.builder()
                .regionId("us-east-1")
                .name("US East Primary")
                .status(RegionStatus.ACTIVE)
                .priority(1)
                .build();

        when(regionRepository.findAll()).thenReturn(List.of(region));
        when(backupRepository.count()).thenReturn(10L);
        when(backupRepository.countByStatus(any())).thenReturn(8L);
        when(drillRepository.findTop20ByOrderByStartedAtDesc()).thenReturn(Collections.emptyList());

        InfrastructurePostureOverviewResponse posture = drService.getInfrastructurePosture();

        assertThat(posture).isNotNull();
        assertThat(posture.primaryRegionId()).isEqualTo("us-east-1");
        assertThat(posture.activeReplicasCount()).isEqualTo(2);
        assertThat(posture.totalCompletedBackups()).isEqualTo(10L);
        assertThat(posture.verifiedBackupsCount()).isEqualTo(8L);
        assertThat(posture.activeResilienceNotices()).isNotEmpty();
    }
}

