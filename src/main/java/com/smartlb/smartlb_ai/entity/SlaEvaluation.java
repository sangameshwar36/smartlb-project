package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.SlaStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Historical SLA compliance evaluation snapshot.
 */
@Entity
@Table(
    name = "sla_evaluations",
    indexes = {
        @Index(name = "idx_sla_eval_config_id", columnList = "sla_config_id"),
        @Index(name = "idx_sla_eval_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_sla_eval_evaluated_at", columnList = "evaluated_at")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SlaEvaluation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sla_config_id", nullable = false)
    private Long slaConfigId;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "website_id")
    private Long websiteId;

    @Column(name = "window_start", nullable = false)
    private Instant windowStart;

    @Column(name = "window_end", nullable = false)
    private Instant windowEnd;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private SlaStatus status;

    @Column(name = "availability_pct")
    private Double availabilityPct;

    @Column(name = "p95_latency_ms")
    private Double p95LatencyMs;

    @Column(name = "p99_latency_ms")
    private Double p99LatencyMs;

    @Column(name = "error_rate_pct")
    private Double errorRatePct;

    @Column(name = "latency_compliance_pct")
    private Double latencyCompliancePct;

    @Column(name = "total_requests", nullable = false)
    @Builder.Default
    private Long totalRequests = 0L;

    @Column(name = "failed_requests", nullable = false)
    @Builder.Default
    private Long failedRequests = 0L;

    @Column(name = "downtime_seconds", nullable = false)
    @Builder.Default
    private Long downtimeSeconds = 0L;

    @Column(name = "remaining_error_budget_pct")
    private Double remainingErrorBudgetPct;

    @Column(name = "compliance_summary", length = 2000)
    private String complianceSummary;

    @Column(name = "evaluated_at", nullable = false)
    private Instant evaluatedAt;

    @PrePersist
    protected void onCreate() {
        if (this.evaluatedAt == null) {
            this.evaluatedAt = Instant.now();
        }
    }
}

