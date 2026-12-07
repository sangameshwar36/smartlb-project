package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.GlobalRoutingStrategy;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Configuration defining the Global Traffic Management policy for routing
 * across geographical regions for a specific website or as platform default.
 */
@Entity
@Table(
    name = "global_routing_configurations",
    indexes = {
        @Index(name = "idx_gtm_website_id", columnList = "website_id"),
        @Index(name = "idx_gtm_tenant_id", columnList = "tenant_id")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GlobalRoutingConfiguration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "website_id")
    private Long websiteId;

    @Column(name = "tenant_id")
    private Long tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "strategy", nullable = false, length = 40)
    @Builder.Default
    private GlobalRoutingStrategy strategy = GlobalRoutingStrategy.PRIMARY_SECONDARY;

    @Column(name = "primary_region_id", nullable = false, length = 64)
    @Builder.Default
    private String primaryRegionId = "us-east-1";

    @Column(name = "secondary_region_id", length = 64)
    private String secondaryRegionId;

    @Column(name = "failover_threshold", nullable = false)
    @Builder.Default
    private Integer failoverThreshold = 3;

    @Column(name = "cooldown_seconds", nullable = false)
    @Builder.Default
    private Integer cooldownSeconds = 300;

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

