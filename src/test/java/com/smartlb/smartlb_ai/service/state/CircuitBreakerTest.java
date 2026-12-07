package com.smartlb.smartlb_ai.service.state;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.CircuitBreakerState;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CircuitBreakerTest {

    private BackendStateTracker tracker;
    private BackendServer server;

    @BeforeEach
    void setUp() {
        tracker = new BackendStateTracker();
        server = BackendServer.builder()
            .id(101L)
            .name("srv-1")
            .host("10.0.0.1")
            .port(8080)
            .healthStatus(HealthStatus.HEALTHY)
            .build();
        tracker.getOrCreate(server);
    }

    @Test
    void initialState_isClosedAndEligible() {
        assertThat(tracker.getCircuitBreakerState(server)).isEqualTo(CircuitBreakerState.CLOSED);
        assertThat(tracker.isCircuitBreakerEligible(server)).isTrue();
    }

    @Test
    void failureThresholdReached_tripsCircuitBreakerToOpen() {
        // Record 2 failures with threshold=3, openDuration=1
        tracker.recordProxyFailure(101L, 3, 1);
        tracker.recordProxyFailure(101L, 3, 1);
        assertThat(tracker.getCircuitBreakerState(server)).isEqualTo(CircuitBreakerState.CLOSED);
        assertThat(tracker.isCircuitBreakerEligible(server)).isTrue();

        // 3rd failure trips the circuit
        tracker.recordProxyFailure(101L, 3, 1);
        assertThat(tracker.getCircuitBreakerState(server)).isEqualTo(CircuitBreakerState.OPEN);
        assertThat(tracker.isCircuitBreakerEligible(server)).isFalse();
    }

    @Test
    void openState_transitionsToHalfOpenAfterDuration() throws InterruptedException {
        // Trip to OPEN with 1s duration
        tracker.tripCircuitBreaker(101L, 1);
        assertThat(tracker.getCircuitBreakerState(server)).isEqualTo(CircuitBreakerState.OPEN);
        assertThat(tracker.isCircuitBreakerEligible(server)).isFalse();

        // Wait 1.1s for open duration to elapse
        Thread.sleep(1100);

        // State check should observe expiration and transition to HALF_OPEN
        assertThat(tracker.getCircuitBreakerState(server)).isEqualTo(CircuitBreakerState.HALF_OPEN);
        assertThat(tracker.isCircuitBreakerEligible(server)).isTrue();
    }

    @Test
    void halfOpen_successfulProbesCloseCircuit() throws InterruptedException {
        tracker.tripCircuitBreaker(101L, 1);
        Thread.sleep(1100);

        assertThat(tracker.getCircuitBreakerState(server)).isEqualTo(CircuitBreakerState.HALF_OPEN);

        // First probe success
        tracker.recordProxySuccess(101L);
        assertThat(tracker.getCircuitBreakerState(server)).isEqualTo(CircuitBreakerState.HALF_OPEN);

        // Second probe success -> resets to CLOSED
        tracker.recordProxySuccess(101L);
        assertThat(tracker.getCircuitBreakerState(server)).isEqualTo(CircuitBreakerState.CLOSED);
        assertThat(tracker.isCircuitBreakerEligible(server)).isTrue();
    }

    @Test
    void halfOpen_failureReopensCircuit() throws InterruptedException {
        tracker.tripCircuitBreaker(101L, 1);
        Thread.sleep(1100);

        assertThat(tracker.getCircuitBreakerState(server)).isEqualTo(CircuitBreakerState.HALF_OPEN);

        // Any failure in HALF_OPEN re-opens circuit
        tracker.recordProxyFailure(101L, 3, 1);
        assertThat(tracker.getCircuitBreakerState(server)).isEqualTo(CircuitBreakerState.OPEN);
        assertThat(tracker.isCircuitBreakerEligible(server)).isFalse();
    }

    @Test
    void manualReset_restoresClosedStateImmediately() {
        tracker.tripCircuitBreaker(101L, 10);
        assertThat(tracker.getCircuitBreakerState(server)).isEqualTo(CircuitBreakerState.OPEN);

        tracker.resetCircuitBreaker(101L);
        assertThat(tracker.getCircuitBreakerState(server)).isEqualTo(CircuitBreakerState.CLOSED);
        assertThat(tracker.isCircuitBreakerEligible(server)).isTrue();
    }
}
