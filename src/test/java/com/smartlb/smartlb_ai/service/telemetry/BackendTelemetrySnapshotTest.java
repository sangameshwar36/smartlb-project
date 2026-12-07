package com.smartlb.smartlb_ai.service.telemetry;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("BackendTelemetrySnapshot Unit Tests")
class BackendTelemetrySnapshotTest {

    @Test
    @DisplayName("Snapshot with full metrics hasReliableMetrics returns true")
    void snapshotWithFullMetrics() {
        Instant now = Instant.now();
        BackendTelemetrySnapshot snapshot = new BackendTelemetrySnapshot(
            101L,
            3,
            45.5,
            80.0,
            2.5,
            120L,
            now,
            true,
            false
        );

        assertThat(snapshot.backendId()).isEqualTo(101L);
        assertThat(snapshot.activeRequests()).isEqualTo(3);
        assertThat(snapshot.avgLatencyMs()).isEqualTo(45.5);
        assertThat(snapshot.p95LatencyMs()).isEqualTo(80.0);
        assertThat(snapshot.errorRatePercent()).isEqualTo(2.5);
        assertThat(snapshot.totalRequestsRecorded()).isEqualTo(120L);
        assertThat(snapshot.observedAt()).isEqualTo(now);
        assertThat(snapshot.available()).isTrue();
        assertThat(snapshot.stale()).isFalse();
        assertThat(snapshot.hasReliableMetrics()).isTrue();
    }

    @Test
    @DisplayName("Snapshot with unavailable metrics explicitly represents missing values")
    void snapshotUnavailable() {
        BackendTelemetrySnapshot snapshot = BackendTelemetrySnapshot.unavailable(102L, 5);

        assertThat(snapshot.backendId()).isEqualTo(102L);
        assertThat(snapshot.activeRequests()).isEqualTo(5);
        assertThat(snapshot.avgLatencyMs()).isNull();
        assertThat(snapshot.p95LatencyMs()).isNull();
        assertThat(snapshot.errorRatePercent()).isNull();
        assertThat(snapshot.totalRequestsRecorded()).isEqualTo(0L);
        assertThat(snapshot.available()).isFalse();
        assertThat(snapshot.stale()).isFalse();
        assertThat(snapshot.hasReliableMetrics()).isFalse();
    }

    @Test
    @DisplayName("Stale metrics are flagged and hasReliableMetrics returns false")
    void snapshotStaleMetrics() {
        BackendTelemetrySnapshot snapshot = new BackendTelemetrySnapshot(
            103L,
            0,
            25.0,
            30.0,
            0.0,
            50L,
            Instant.now(),
            true,
            true // stale
        );

        assertThat(snapshot.available()).isTrue();
        assertThat(snapshot.stale()).isTrue();
        assertThat(snapshot.hasReliableMetrics()).isFalse();
    }
}
