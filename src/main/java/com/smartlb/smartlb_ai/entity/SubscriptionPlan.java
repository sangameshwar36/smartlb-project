package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.PlanTier;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Configurable subscription plan defining tier pricing, quotas, and feature entitlements.
 */
@Entity
@Table(
    name = "subscription_plans",
    indexes = {
        @Index(name = "idx_subscription_plans_tier", columnList = "tier"),
        @Index(name = "idx_subscription_plans_active", columnList = "is_active")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubscriptionPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "plan_key", nullable = false, unique = true, length = 50)
    private String planKey;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "tier", nullable = false, length = 30)
    private PlanTier tier;

    @Column(name = "price_monthly", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal priceMonthly = BigDecimal.ZERO;

    @Column(name = "currency", nullable = false, length = 10)
    @Builder.Default
    private String currency = "USD";

    // Quotas (-1 represents unlimited)
    @Column(name = "max_websites", nullable = false)
    @Builder.Default
    private int maxWebsites = 1;

    @Column(name = "max_backends_per_website", nullable = false)
    @Builder.Default
    private int maxBackendsPerWebsite = 2;

    @Column(name = "monthly_request_quota", nullable = false)
    @Builder.Default
    private long monthlyRequestQuota = 100_000L;

    @Column(name = "max_bandwidth_bytes", nullable = false)
    @Builder.Default
    private long maxBandwidthBytes = 10L * 1024 * 1024 * 1024; // 10 GB

    @Column(name = "overage_price_per_thousand_requests", nullable = false, precision = 10, scale = 4)
    @Builder.Default
    private BigDecimal overagePricePerThousandRequests = new BigDecimal("0.0500");

    // Feature Entitlement Flags
    @Column(name = "allow_intelligent_routing", nullable = false)
    @Builder.Default
    private boolean allowIntelligentRouting = false;

    @Column(name = "allow_predictive_scaling", nullable = false)
    @Builder.Default
    private boolean allowPredictiveScaling = false;

    @Column(name = "allow_anomaly_detection", nullable = false)
    @Builder.Default
    private boolean allowAnomalyDetection = false;

    @Column(name = "allow_custom_sla", nullable = false)
    @Builder.Default
    private boolean allowCustomSla = false;

    @Column(name = "allow_multi_region", nullable = false)
    @Builder.Default
    private boolean allowMultiRegion = false;

    @Column(name = "priority_support", nullable = false)
    @Builder.Default
    private boolean prioritySupport = false;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private boolean isActive = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}

