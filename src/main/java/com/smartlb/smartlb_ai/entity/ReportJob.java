package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.ReportFormat;
import com.smartlb.smartlb_ai.enums.ReportStatus;
import com.smartlb.smartlb_ai.enums.ReportType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Persisted record and content of an operational or compliance report generation job.
 */
@Entity
@Table(
    name = "report_jobs",
    indexes = {
        @Index(name = "idx_report_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_report_status", columnList = "status"),
        @Index(name = "idx_report_created_at", columnList = "created_at")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "website_id")
    private Long websiteId;

    @Enumerated(EnumType.STRING)
    @Column(name = "report_type", nullable = false, length = 40)
    private ReportType reportType;

    @Enumerated(EnumType.STRING)
    @Column(name = "format", nullable = false, length = 10)
    private ReportFormat format;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private ReportStatus status = ReportStatus.PENDING;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "file_name", nullable = false, length = 200)
    private String fileName;

    @Column(name = "period_start", nullable = false)
    private Instant periodStart;

    @Column(name = "period_end", nullable = false)
    private Instant periodEnd;

    @Column(name = "data_completeness_pct", nullable = false)
    @Builder.Default
    private Double dataCompletenessPct = 100.0;

    @Column(name = "file_content")
    private byte[] fileContent;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}

