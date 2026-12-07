package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.PeriodType;
import com.smartlb.smartlb_ai.enums.ServiceType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Historical aggregated uptime and availability measurement record.
 */
@Entity
@Table(
    name = "availability_records",
    indexes = {
        @Index(name = "idx_avail_tenant_window", columnList = "tenant_id, window_start"),
        @Index(name = "idx_avail_website_window", columnList = "website_id, window_start"),
        @Index(name = "idx_avail_backend_window", columnList = "backend_id, window_start")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AvailabilityRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "website_id")
    private Long websiteId;

    @Column(name = "backend_id")
    private Long backendId;

    @Enumerated(EnumType.STRING)
    @Column(name = "period_type", nullable = false, length = 30)
    private PeriodType periodType;

    @Enumerated(EnumType.STRING)
    @Column(name = "service_type", nullable = false, length = 30)
    @Builder.Default
    private ServiceType serviceType = ServiceType.WEBSITE;

    @Column(name = "window_start", nullable = false)
    private Instant windowStart;

    @Column(name = "window_end", nullable = false)
    private Instant windowEnd;

    @Column(name = "total_time_seconds", nullable = false)
    private Long totalTimeSeconds;

    @Column(name = "downtime_seconds", nullable = false)
    private Long downtimeSeconds;

    @Column(name = "uptime_seconds", nullable = false)
    private Long uptimeSeconds;

    @Column(name = "availability_pct", nullable = false)
    private Double availabilityPct;

    @Column(name = "incident_count", nullable = false)
    @Builder.Default
    private Integer incidentCount = 0;

    @Column(name = "probe_count", nullable = false)
    @Builder.Default
    private Long probeCount = 0L;

    @Column(name = "failed_probe_count", nullable = false)
    @Builder.Default
    private Long failedProbeCount = 0L;

    @Column(name = "data_completeness_pct", nullable = false)
    @Builder.Default
    private Double dataCompletenessPct = 100.0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}

