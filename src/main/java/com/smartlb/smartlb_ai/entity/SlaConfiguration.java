package com.smartlb.smartlb_ai.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Service Level Agreement (SLA) target definition configured per tenant and optionally per website.
 */
@Entity
@Table(
    name = "sla_configurations",
    indexes = {
        @Index(name = "idx_sla_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_sla_website_id", columnList = "website_id"),
        @Index(name = "idx_sla_enabled", columnList = "enabled")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SlaConfiguration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "website_id")
    private Long websiteId;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "target_availability_pct", nullable = false)
    @Builder.Default
    private Double targetAvailabilityPct = 99.9;

    @Column(name = "max_latency_ms", nullable = false)
    @Builder.Default
    private Long maxLatencyMs = 300L;

    @Column(name = "target_latency_pct", nullable = false)
    @Builder.Default
    private Double targetLatencyPct = 95.0;

    @Column(name = "max_error_rate_pct", nullable = false)
    @Builder.Default
    private Double maxErrorRatePct = 1.0;

    @Column(name = "max_p95_latency_ms")
    private Long maxP95LatencyMs;

    @Column(name = "max_p99_latency_ms")
    private Long maxP99LatencyMs;

    @Column(name = "measurement_window_hours", nullable = false)
    @Builder.Default
    private Integer measurementWindowHours = 24;

    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}

