package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.BudgetScope;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Tracks infrastructure spending limits and automated overrun thresholds
 * at tenant, regional, or website scope.
 */
@Entity
@Table(
    name = "infrastructure_budgets",
    indexes = {
        @Index(name = "idx_budget_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_budget_scope", columnList = "scope")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InfrastructureBudget {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 50)
    private BudgetScope scope;

    @Column(name = "scope_target_id", length = 100)
    private String scopeTargetId; // e.g. region name "us-east-1" or websiteId "10"

    @Column(name = "monthly_budget_limit", precision = 12, scale = 2, nullable = false)
    private BigDecimal monthlyBudgetLimit;

    @Column(name = "alert_threshold_percent", precision = 5, scale = 2, nullable = false)
    @Builder.Default
    private BigDecimal alertThresholdPercent = new BigDecimal("80.00");

    @Column(name = "current_spend", precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal currentSpend = BigDecimal.ZERO;

    @Column(name = "forecasted_spend", precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal forecastedSpend = BigDecimal.ZERO;

    @Column(name = "currency", nullable = false, length = 10)
    @Builder.Default
    private String currency = "USD";

    @Column(name = "notification_channel", length = 100)
    @Builder.Default
    private String notificationChannel = "EMAIL"; // EMAIL, SLACK, WEBHOOK

    @Column(name = "alert_active", nullable = false)
    @Builder.Default
    private Boolean alertActive = false;

    @Column(name = "last_alert_sent_at")
    private Instant lastAlertSentAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }
}

