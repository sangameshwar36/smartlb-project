package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.ApprovalRequestType;
import com.smartlb.smartlb_ai.enums.ApprovalStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Two-person rule administrative approval workflow for privileged actions.
 */
@Entity
@Table(name = "approval_requests", indexes = {
        @Index(name = "idx_approval_requests_status", columnList = "status"),
        @Index(name = "idx_approval_requests_type", columnList = "request_type"),
        @Index(name = "idx_approval_requests_expires", columnList = "expires_at")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApprovalRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, length = 50)
    private ApprovalRequestType requestType;

    @Column(name = "target_resource", nullable = false, length = 200)
    private String targetResource;

    @Column(name = "requestor_email", nullable = false, length = 150)
    private String requestorEmail;

    @Column(name = "approver_email", length = 150)
    private String approverEmail;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 25)
    @Builder.Default
    private ApprovalStatus status = ApprovalStatus.PENDING;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "comments", length = 1000)
    private String comments;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}
