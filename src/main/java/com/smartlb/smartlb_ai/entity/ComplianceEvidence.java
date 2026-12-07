package com.smartlb.smartlb_ai.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Compliance evidence item verifying control operational effectiveness.
 */
@Entity
@Table(name = "compliance_evidence", indexes = {
        @Index(name = "idx_compliance_evidence_control", columnList = "control_code"),
        @Index(name = "idx_compliance_evidence_status", columnList = "status"),
        @Index(name = "idx_compliance_evidence_collected", columnList = "collected_at")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ComplianceEvidence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "control_code", nullable = false, length = 30)
    private String controlCode;

    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Column(name = "evidence_type", nullable = false, length = 50)
    private String evidenceType;

    @Column(name = "collected_at", nullable = false)
    private Instant collectedAt;

    @Column(name = "collected_by", nullable = false, length = 100)
    private String collectedBy;

    @Column(name = "storage_reference", length = 500)
    private String storageReference;

    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private String status = "VALID";

    @Column(name = "notes", length = 1000)
    private String notes;

    @PrePersist
    protected void onCreate() {
        if (this.collectedAt == null) {
            this.collectedAt = Instant.now();
        }
    }
}
