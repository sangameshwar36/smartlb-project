package com.smartlb.smartlb_ai.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Data retention policy configuration per category with legal hold safeguards.
 */
@Entity
@Table(name = "retention_policies", indexes = {
        @Index(name = "idx_retention_policies_category", columnList = "data_category", unique = true)
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RetentionPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "data_category", nullable = false, unique = true, length = 60)
    private String dataCategory;

    @Column(name = "retention_days", nullable = false)
    @Builder.Default
    private int retentionDays = 365;

    @Column(name = "is_legal_hold", nullable = false)
    @Builder.Default
    private boolean isLegalHold = false;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
