package com.smartlb.smartlb_ai.service.canary;

import com.smartlb.smartlb_ai.dto.canary.CanaryEvaluationResponse;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("CanaryEvaluationService Unit Tests")
class CanaryEvaluationServiceTest {

    @Mock
    private AuditLoggingService auditLoggingService;

    private CanaryEvaluationService canaryService;

    @BeforeEach
    void setUp() {
        canaryService = new CanaryEvaluationService(auditLoggingService);
        canaryService.setBaselineMetrics(0.05, 40.0); // 0.05% error rate, 40ms P99 latency
    }

    @Test
    @DisplayName("Healthy metrics allow progressive canary promotion from 5% to 100%")
    void testHealthyPromotion() {
        canaryService.startCanary("v1.2.0-canary", 5);
        assertThat(canaryService.getCanaryStatus().currentWeight()).isEqualTo(5);
        assertThat(canaryService.getCanaryStatus().status()).isEqualTo("IN_PROGRESS");

        // Stage 1: 5% healthy
        CanaryEvaluationResponse eval1 = canaryService.evaluateCanary(0.06, 42.0, false);
        assertThat(eval1.healthy()).isTrue();
        assertThat(eval1.status()).isEqualTo("HEALTHY");

        // Stage 2: promote to 20%
        canaryService.promoteCanary(20);
        assertThat(canaryService.getCanaryStatus().currentWeight()).isEqualTo(20);

        // Stage 3: promote to 50%
        canaryService.promoteCanary(50);
        assertThat(canaryService.getCanaryStatus().currentWeight()).isEqualTo(50);

        // Stage 4: promote to 100% (full production adoption)
        canaryService.promoteCanary(100);
        CanaryEvaluationResponse finalStatus = canaryService.getCanaryStatus();
        assertThat(finalStatus.currentWeight()).isEqualTo(100);
        assertThat(finalStatus.status()).isEqualTo("PROMOTED");
        assertThat(finalStatus.stableVersion()).isEqualTo("v1.2.0-canary");

        verify(auditLoggingService).logEvent(
                eq(AuditCategory.DEPLOYMENT),
                eq("CANARY_PROMOTED_TO_PRODUCTION"),
                anyString(), anyString(), anyLong(), anyLong(),
                anyString(), anyString(), eq(AuditStatus.SUCCESS),
                anyMap(), anyString(), anyString()
        );
    }

    @Test
    @DisplayName("HTTP 5xx error rate delta > 0.5% triggers automatic rollback and resets weight to 0%")
    void testErrorRateDeltaBreachTriggersRollback() {
        canaryService.startCanary("v1.2.0-canary", 10);

        // Baseline: 0.05%, Canary: 0.65% -> delta = 0.60% > 0.50% threshold
        CanaryEvaluationResponse response = canaryService.evaluateCanary(0.65, 41.0, false);

        assertThat(response.healthy()).isFalse();
        assertThat(response.status()).isEqualTo("ROLLED_BACK");
        assertThat(response.currentWeight()).isEqualTo(0);
        assertThat(response.abortReason()).contains("HTTP 5xx error rate delta breach");

        verify(auditLoggingService).logEvent(
                eq(AuditCategory.DEPLOYMENT),
                eq("CANARY_AUTOMATED_ROLLBACK"),
                anyString(), anyString(), anyLong(), anyLong(),
                anyString(), anyString(), eq(AuditStatus.FAILURE),
                anyMap(), anyString(), anyString()
        );
    }

    @Test
    @DisplayName("P99 latency regression > 25% triggers automatic rollback and resets weight to 0%")
    void testLatencyRegressionBreachTriggersRollback() {
        canaryService.startCanary("v1.2.0-canary", 20);

        // Baseline: 40ms, Canary: 55ms -> regression = (15 / 40) = 37.5% > 25% threshold
        CanaryEvaluationResponse response = canaryService.evaluateCanary(0.06, 55.0, false);

        assertThat(response.healthy()).isFalse();
        assertThat(response.status()).isEqualTo("ROLLED_BACK");
        assertThat(response.currentWeight()).isEqualTo(0);
        assertThat(response.abortReason()).contains("P99 latency regression breach");

        verify(auditLoggingService).logEvent(
                eq(AuditCategory.DEPLOYMENT),
                eq("CANARY_AUTOMATED_ROLLBACK"),
                anyString(), anyString(), anyLong(), anyLong(),
                anyString(), anyString(), eq(AuditStatus.FAILURE),
                anyMap(), anyString(), anyString()
        );
    }

    @Test
    @DisplayName("Circuit breaker trip on canary pool triggers automatic rollback and resets weight to 0%")
    void testCircuitBreakerTripTriggersRollback() {
        canaryService.startCanary("v1.2.0-canary", 15);

        CanaryEvaluationResponse response = canaryService.evaluateCanary(0.05, 41.0, true);

        assertThat(response.healthy()).isFalse();
        assertThat(response.status()).isEqualTo("ROLLED_BACK");
        assertThat(response.currentWeight()).isEqualTo(0);
        assertThat(response.circuitBreakerTripped()).isTrue();
        assertThat(response.abortReason()).contains("circuit breaker");
    }

    @Test
    @DisplayName("Manual abort by operator immediately resets traffic to 100% stable")
    void testManualAbort() {
        canaryService.startCanary("v1.2.0-canary", 25);
        assertThat(canaryService.getCanaryStatus().currentWeight()).isEqualTo(25);

        canaryService.abortCanary("Manual operator intervention", "SRE_LEAD");

        CanaryEvaluationResponse status = canaryService.getCanaryStatus();
        assertThat(status.currentWeight()).isEqualTo(0);
        assertThat(status.status()).isEqualTo("ROLLED_BACK");
        assertThat(status.abortReason()).isEqualTo("Manual operator intervention");
    }
}
