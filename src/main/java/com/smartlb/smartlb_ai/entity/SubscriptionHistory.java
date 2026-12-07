package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.SubscriptionAction;
import com.smartlb.smartlb_ai.enums.SubscriptionStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Immutable audit log recording every subscription lifecycle action.
 */
@Entity
@Table(
    name = "subscription_history",
    indexes = {
        @Index(name = "idx_subscription_history_tenant", columnList = "tenant_id"),
        @Index(name = "idx_subscription_history_action", columnList = "action"),
        @Index(name = "idx_subscription_history_timestamp", columnList = "timestamp")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubscriptionHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "previous_plan_id")
    private Long previousPlanId;

    @Column(name = "new_plan_id", nullable = false)
    private Long newPlanId;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 30)
    private SubscriptionStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 30)
    private SubscriptionStatus newStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 30)
    private SubscriptionAction action;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "changed_by", nullable = false, length = 100)
    private String changedBy;

    @Column(name = "timestamp", nullable = false, updatable = false)
    private Instant timestamp;

    @PrePersist
    protected void onCreate() {
        if (this.timestamp == null) {
            this.timestamp = Instant.now();
        }
    }
}

