package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.RegionStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Represents a geographically distributed SmartLB-AI platform deployment region
 * (e.g., us-east-1, eu-central-1, ap-south-1) with its own ingress entry points and capacity limits.
 */
@Entity
@Table(
    name = "deployment_regions",
    indexes = {
        @Index(name = "idx_regions_region_id", columnList = "region_id"),
        @Index(name = "idx_regions_status", columnList = "status"),
        @Index(name = "idx_regions_enabled", columnList = "enabled")
    },
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_regions_region_id", columnNames = {"region_id"})
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeploymentRegion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "region_id", nullable = false, unique = true, length = 64)
    private String regionId;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "geographic_location", nullable = false, length = 100)
    private String geographicLocation;

    @Column(name = "public_entry_point", nullable = false, length = 255)
    private String publicEntryPoint;

    @Column(name = "management_endpoint", nullable = false, length = 255)
    private String managementEndpoint;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private RegionStatus status = RegionStatus.ACTIVE;

    @Column(name = "priority", nullable = false)
    @Builder.Default
    private Integer priority = 1;

    @Column(name = "weight", nullable = false)
    @Builder.Default
    private Integer weight = 50;

    @Column(name = "max_rps_capacity", nullable = false)
    @Builder.Default
    private Double maxRpsCapacity = 5000.0;

    @Column(name = "current_rps", nullable = false)
    @Builder.Default
    private Double currentRps = 0.0;

    @Column(name = "active_connections", nullable = false)
    @Builder.Default
    private Integer activeConnections = 0;

    @Column(name = "avg_latency_ms", nullable = false)
    @Builder.Default
    private Double avgLatencyMs = 25.0;

    @Column(name = "error_rate_pct", nullable = false)
    @Builder.Default
    private Double errorRatePct = 0.0;

    @Column(name = "consecutive_health_failures", nullable = false)
    @Builder.Default
    private Integer consecutiveHealthFailures = 0;

    @Column(name = "last_health_check_time")
    private Instant lastHealthCheckTime;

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

