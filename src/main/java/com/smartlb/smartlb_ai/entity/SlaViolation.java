package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.AlertSeverity;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Concrete record of an SLA objective breach with verifiable measurement evidence.
 */
@Entity
@Table(
    name = "sla_violations",
    indexes = {
        @Index(name = "idx_sla_violation_config_id", columnList = "sla_config_id"),
        @Index(name = "idx_sla_violation_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_sla_violation_created_at", columnList = "created_at")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SlaViolation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sla_config_id", nullable = false)
    private Long slaConfigId;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "website_id")
    private Long websiteId;

    @Column(name = "metric_name", nullable = false, length = 100)
    private String metricName;

    @Column(name = "actual_value", nullable = false)
    private Double actualValue;

    @Column(name = "target_value", nullable = false)
    private Double targetValue;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 20)
    @Builder.Default
    private AlertSeverity severity = AlertSeverity.CRITICAL;

    @Column(name = "violation_start", nullable = false)
    private Instant violationStart;

    @Column(name = "violation_end", nullable = false)
    private Instant violationEnd;

    @Column(name = "evidence_summary", length = 2000)
    private String evidenceSummary;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}

