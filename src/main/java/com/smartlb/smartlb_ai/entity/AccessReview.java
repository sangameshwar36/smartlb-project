package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.ReviewDecision;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Access governance record verifying privileged roles and permissions with
 * separation of duties.
 */
@Entity
@Table(name = "access_reviews", indexes = {
        @Index(name = "idx_access_reviews_user", columnList = "user_id"),
        @Index(name = "idx_access_reviews_decision", columnList = "decision"),
        @Index(name = "idx_access_reviews_due", columnList = "review_due_date")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccessReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "user_email", nullable = false, length = 150)
    private String userEmail;

    @Column(name = "role_reviewed", nullable = false, length = 50)
    private String roleReviewed;

    @Column(name = "tenant_id")
    private Long tenantId;

    @Column(name = "reviewer_id")
    private Long reviewerId;

    @Column(name = "reviewer_email", length = 150)
    private String reviewerEmail;

    @Enumerated(EnumType.STRING)
    @Column(name = "decision", nullable = false, length = 20)
    @Builder.Default
    private ReviewDecision decision = ReviewDecision.PENDING;

    @Column(name = "justification", length = 500)
    private String justification;

    @Column(name = "review_due_date", nullable = false)
    private Instant reviewDueDate;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}
