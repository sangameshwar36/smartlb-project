package com.smartlb.smartlb_ai.service.finops;

import com.smartlb.smartlb_ai.dto.finops.RecommendationApplyResult;
import com.smartlb.smartlb_ai.entity.AlertRecord;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.CostOptimizationRecommendation;
import com.smartlb.smartlb_ai.enums.AlertSeverity;
import com.smartlb.smartlb_ai.enums.AlertType;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.OptimizationCategory;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.CostOptimizationRecommendationRepository;
import com.smartlb.smartlb_ai.service.alert.AlertingService;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("SpendAnomalyGuardrailService Unit Tests")
class SpendAnomalyGuardrailServiceTest {

    @Mock
    private CostOptimizationRecommendationRepository recommendationRepository;

    @Mock
    private BackendServerRepository backendServerRepository;

    @Mock
    private AlertingService alertingService;

    @Mock
    private AuditLoggingService auditLoggingService;

    @InjectMocks
    private SpendAnomalyGuardrailService guardrailService;

    private CostOptimizationRecommendation sampleRec;

    @BeforeEach
    void setUp() {
        sampleRec = CostOptimizationRecommendation.builder()
            .id(1L)
            .recommendationUuid("rec_idle_server_501")
            .tenantId(10L)
            .category(OptimizationCategory.IDLE_CONTAINERS)
            .affectedResource("backend-server-501 (10.0.1.5:8080)")
            .currentConfiguration("Disabled / Inactive")
            .suggestedConfiguration("Prune inactive backend server")
            .estimatedMonthlySavings(new BigDecimal("18.50"))
            .status("OPEN")
            .build();
    }

    @Test
    @DisplayName("evaluateDailySpendAnomaly triggers alert and audit log on > 20% surge")
    void evaluateDailySpendAnomaly_SurgeSpikeTriggersAlertAndAudit() {
        BigDecimal baseline = new BigDecimal("100.00");
        BigDecimal current = new BigDecimal("125.00"); // 25% surge

        AlertRecord mockAlert = AlertRecord.builder().id(99L).build();
        when(alertingService.createOrDeduplicateAlert(
            eq(10L), isNull(), eq(AlertType.FINOPS_SPEND_ANOMALY), eq(AlertSeverity.WARNING),
            anyString(), anyString(), anyString()
        )).thenReturn(mockAlert);

        boolean anomaly = guardrailService.evaluateDailySpendAnomaly(current, baseline, 10L);

        assertThat(anomaly).isTrue();
        verify(alertingService).createOrDeduplicateAlert(
            eq(10L), isNull(), eq(AlertType.FINOPS_SPEND_ANOMALY), eq(AlertSeverity.WARNING),
            anyString(), anyString(), contains("finops-spend-spike-10-")
        );
        verify(auditLoggingService).logEvent(
            eq(AuditCategory.CONFIGURATION),
            eq("FINOPS_SPEND_SPIKE_DETECTED"),
            anyString(),
            anyString(),
            anyLong(),
            eq(10L),
            eq("CLOUD_BILLING"),
            anyString(),
            any(),
            anyMap(),
            anyString(),
            anyString()
        );
    }

    @Test
    @DisplayName("evaluateDailySpendAnomaly returns false when spend is within normal threshold")
    void evaluateDailySpendAnomaly_NormalSpendDoesNotTriggerAlert() {
        BigDecimal baseline = new BigDecimal("100.00");
        BigDecimal current = new BigDecimal("105.00"); // 5% increase

        boolean anomaly = guardrailService.evaluateDailySpendAnomaly(current, baseline, 10L);

        assertThat(anomaly).isFalse();
        verifyNoInteractions(alertingService);
        verifyNoInteractions(auditLoggingService);
    }

    @Test
    @DisplayName("scanIdleResources identifies disabled backend servers and creates recommendations")
    void scanIdleResources_IdentifiesDisabledServers() {
        BackendServer idleServer = BackendServer.builder()
            .id(501L)
            .host("10.0.1.5")
            .port(8080)
            .enabled(false)
            .build();

        when(backendServerRepository.findAll()).thenReturn(List.of(idleServer));
        when(recommendationRepository.findByRecommendationUuid("rec_idle_server_501")).thenReturn(Optional.empty());
        when(recommendationRepository.findAll()).thenReturn(List.of(sampleRec));

        List<CostOptimizationRecommendation> recs = guardrailService.scanIdleResources();

        assertThat(recs).hasSize(1);
        verify(recommendationRepository).save(any(CostOptimizationRecommendation.class));
    }

    @Test
    @DisplayName("applyRecommendation with dryRun=true previews savings without altering infrastructure")
    void applyRecommendation_DryRunPreviewDoesNotMutateState() {
        when(recommendationRepository.findByRecommendationUuid("rec_idle_server_501"))
            .thenReturn(Optional.of(sampleRec));

        RecommendationApplyResult result = guardrailService.applyRecommendation("rec_idle_server_501", true, 1L);

        assertThat(result.dryRun()).isTrue();
        assertThat(result.status()).isEqualTo("DRY_RUN_PREVIEW");
        assertThat(result.estimatedMonthlySavings()).isEqualByComparingTo(new BigDecimal("18.50"));
        assertThat(result.message()).contains("Dry-run preview");

        verify(recommendationRepository, never()).save(any());
        verifyNoInteractions(auditLoggingService);
    }

    @Test
    @DisplayName("applyRecommendation with dryRun=false applies pruning, updates status to APPLIED, and logs audit")
    void applyRecommendation_ActiveApplyMutatesStateAndLogsAudit() {
        BackendServer server = BackendServer.builder().id(501L).enabled(true).build();
        when(recommendationRepository.findByRecommendationUuid("rec_idle_server_501"))
            .thenReturn(Optional.of(sampleRec));
        when(backendServerRepository.findById(501L)).thenReturn(Optional.of(server));

        RecommendationApplyResult result = guardrailService.applyRecommendation("rec_idle_server_501", false, 42L);

        assertThat(result.dryRun()).isFalse();
        assertThat(result.status()).isEqualTo("APPLIED");
        assertThat(sampleRec.getStatus()).isEqualTo("APPLIED");

        verify(recommendationRepository).save(sampleRec);
        verify(backendServerRepository).save(server);
        verify(auditLoggingService).logEvent(
            eq(AuditCategory.CONFIGURATION),
            eq("FINOPS_RECOMMENDATION_APPLIED"),
            anyString(),
            anyString(),
            eq(42L),
            eq(10L),
            eq("INFRASTRUCTURE_RESOURCE"),
            eq("rec_idle_server_501"),
            any(),
            anyMap(),
            anyString(),
            anyString()
        );
    }
}
