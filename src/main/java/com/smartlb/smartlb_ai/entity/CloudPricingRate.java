package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.enums.InfrastructureResourceType;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Stores configurable pricing rates for cloud and on-premise infrastructure.
 * Uses decimal-safe BigDecimal for financial fidelity.
 */
@Entity
@Table(
    name = "cloud_pricing_rates",
    indexes = {
        @Index(name = "idx_pricing_provider_region", columnList = "provider, region"),
        @Index(name = "idx_pricing_resource_type", columnList = "resource_type")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CloudPricingRate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 50)
    private CloudProvider provider;

    @Column(name = "region", nullable = false, length = 50)
    private String region;

    @Enumerated(EnumType.STRING)
    @Column(name = "resource_type", nullable = false, length = 50)
    private InfrastructureResourceType resourceType;

    @Column(name = "tier_or_size", nullable = false, length = 100)
    private String tierOrSize; // e.g. "t3.medium", "standard", "egress_per_gb"

    @Column(name = "unit_price_hourly", precision = 12, scale = 4, nullable = false)
    private BigDecimal unitPriceHourly;

    @Column(name = "unit_price_monthly", precision = 12, scale = 4)
    private BigDecimal unitPriceMonthly;

    @Column(name = "currency", nullable = false, length = 10)
    @Builder.Default
    private String currency = "USD";

    @Column(name = "effective_from", nullable = false)
    private Instant effectiveFrom;

    @Column(name = "effective_to")
    private Instant effectiveTo;

    @Column(name = "description", length = 255)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (effectiveFrom == null) {
            effectiveFrom = Instant.now();
        }
    }
}

