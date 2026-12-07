package com.smartlb.smartlb_ai.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Historical aggregated telemetry entity stored in PostgreSQL.
 * Aggregates proxy traffic into time windows (e.g., 10 seconds) per website and backend server.
 */
@Entity
@Table(
    name = "telemetry_aggregates",
    indexes = {
        @Index(name = "idx_telemetry_tenant_window", columnList = "tenant_id, window_start"),
        @Index(name = "idx_telemetry_website_window", columnList = "website_id, window_start"),
        @Index(name = "idx_telemetry_backend_window", columnList = "backend_id, window_start"),
        @Index(name = "idx_telemetry_window_start", columnList = "window_start")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TelemetryAggregate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "website_id", nullable = false)
    private Long websiteId;

    @Column(name = "backend_id", nullable = false)
    private Long backendId;

    @Column(name = "window_start", nullable = false)
    private Instant windowStart;

    @Column(name = "window_end", nullable = false)
    private Instant windowEnd;

    @Column(name = "total_requests", nullable = false)
    @Builder.Default
    private long totalRequests = 0;

    @Column(name = "successful_requests", nullable = false)
    @Builder.Default
    private long successfulRequests = 0;

    @Column(name = "error_4xx_count", nullable = false)
    @Builder.Default
    private long error4xxCount = 0;

    @Column(name = "error_5xx_count", nullable = false)
    @Builder.Default
    private long error5xxCount = 0;

    @Column(name = "timeout_count", nullable = false)
    @Builder.Default
    private long timeoutCount = 0;

    @Column(name = "connection_failure_count", nullable = false)
    @Builder.Default
    private long connectionFailureCount = 0;

    @Column(name = "avg_latency_ms", nullable = false)
    @Builder.Default
    private double avgLatencyMs = 0.0;

    @Column(name = "p50_latency_ms", nullable = false)
    @Builder.Default
    private double p50LatencyMs = 0.0;

    @Column(name = "p95_latency_ms", nullable = false)
    @Builder.Default
    private double p95LatencyMs = 0.0;

    @Column(name = "p99_latency_ms", nullable = false)
    @Builder.Default
    private double p99LatencyMs = 0.0;

    @Column(name = "min_latency_ms", nullable = false)
    @Builder.Default
    private long minLatencyMs = 0;

    @Column(name = "max_latency_ms", nullable = false)
    @Builder.Default
    private long maxLatencyMs = 0;

    @Column(name = "requests_per_sec", nullable = false)
    @Builder.Default
    private double requestsPerSec = 0.0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
