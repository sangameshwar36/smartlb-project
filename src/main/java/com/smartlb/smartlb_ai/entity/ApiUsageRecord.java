package com.smartlb.smartlb_ai.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Developer API telemetry record for analytics and rate-limit tracking.
 */
@Entity
@Table(
    name = "api_usage_records",
    indexes = {
        @Index(name = "idx_api_usage_tenant", columnList = "tenant_id"),
        @Index(name = "idx_api_usage_key", columnList = "api_key_id"),
        @Index(name = "idx_api_usage_timestamp", columnList = "timestamp"),
        @Index(name = "idx_api_usage_endpoint", columnList = "endpoint")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApiUsageRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "api_key_id")
    private Long apiKeyId;

    @Column(name = "endpoint", nullable = false, length = 200)
    private String endpoint;

    @Column(name = "http_method", nullable = false, length = 10)
    private String httpMethod;

    @Column(name = "http_status", nullable = false)
    private int httpStatus;

    @Column(name = "latency_ms", nullable = false)
    private long latencyMs;

    @Column(name = "rate_limit_exceeded", nullable = false)
    @Builder.Default
    private boolean rateLimitExceeded = false;

    @Column(name = "timestamp", nullable = false, updatable = false)
    private Instant timestamp;

    @PrePersist
    protected void onCreate() {
        if (this.timestamp == null) {
            this.timestamp = Instant.now();
        }
    }
}

