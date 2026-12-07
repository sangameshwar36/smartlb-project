package com.smartlb.smartlb_ai.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Authoritative billing cycle usage metrics accumulated per tenant.
 */
@Entity
@Table(
    name = "usage_aggregates",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_usage_aggregates_tenant_period", columnNames = {"tenant_id", "billing_period_start"})
    },
    indexes = {
        @Index(name = "idx_usage_aggregates_tenant", columnList = "tenant_id"),
        @Index(name = "idx_usage_aggregates_period", columnList = "billing_period_start, billing_period_end")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UsageAggregate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "billing_period_start", nullable = false)
    private Instant billingPeriodStart;

    @Column(name = "billing_period_end", nullable = false)
    private Instant billingPeriodEnd;

    @Column(name = "total_requests", nullable = false)
    @Builder.Default
    private long totalRequests = 0L;

    @Column(name = "successful_requests", nullable = false)
    @Builder.Default
    private long successfulRequests = 0L;

    @Column(name = "failed_requests", nullable = false)
    @Builder.Default
    private long failedRequests = 0L;

    @Column(name = "total_bytes_transferred", nullable = false)
    @Builder.Default
    private long totalBytesTransferred = 0L;

    @Column(name = "ai_prediction_requests", nullable = false)
    @Builder.Default
    private long aiPredictionRequests = 0L;

    @Column(name = "anomaly_detections", nullable = false)
    @Builder.Default
    private long anomalyDetections = 0L;

    @Column(name = "report_generations", nullable = false)
    @Builder.Default
    private long reportGenerations = 0L;

    @Column(name = "peak_websites", nullable = false)
    @Builder.Default
    private int peakWebsites = 0;

    @Column(name = "peak_backends", nullable = false)
    @Builder.Default
    private int peakBackends = 0;

    @Column(name = "last_updated", nullable = false)
    private Instant lastUpdated;

    @PrePersist
    @PreUpdate
    protected void onUpdate() {
        this.lastUpdated = Instant.now();
    }
}

