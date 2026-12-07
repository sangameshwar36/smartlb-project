package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.FailoverStatus;
import com.smartlb.smartlb_ai.enums.FailoverTrigger;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Audit and historical record of an automated or manual regional failover execution.
 */
@Entity
@Table(
    name = "failover_events",
    indexes = {
        @Index(name = "idx_failover_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_failover_status", columnList = "status"),
        @Index(name = "idx_failover_detected_at", columnList = "detected_at")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FailoverEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id")
    private Long tenantId;

    @Column(name = "website_id")
    private Long websiteId;

    @Column(name = "source_region_id", nullable = false, length = 64)
    private String sourceRegionId;

    @Column(name = "destination_region_id", nullable = false, length = 64)
    private String destinationRegionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", nullable = false, length = 40)
    private FailoverTrigger triggerType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private FailoverStatus status = FailoverStatus.DETECTED;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "initiated_by", length = 100)
    private String initiatedBy;

    @Column(name = "evidence_json", length = 2000)
    private String evidenceJson;

    @Column(name = "detected_at", nullable = false)
    private Instant detectedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @PrePersist
    protected void onCreate() {
        if (this.detectedAt == null) {
            this.detectedAt = Instant.now();
        }
    }
}

