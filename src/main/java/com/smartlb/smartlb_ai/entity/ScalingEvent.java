package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.ScalingOperationStatus;
import com.smartlb.smartlb_ai.enums.ScalingTriggerType;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * Historical audit log of auto-scaling events and outcomes.
 */
@Entity
@Table(
    name = "scaling_events",
    indexes = {
        @Index(name = "idx_scaling_events_website_id", columnList = "website_id"),
        @Index(name = "idx_scaling_events_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_scaling_events_created_at", columnList = "created_at")
    }
)
public class ScalingEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "website_id", nullable = false)
    private Long websiteId;

    @Column(name = "previous_replicas", nullable = false)
    private Integer previousReplicas;

    @Column(name = "target_replicas", nullable = false)
    private Integer targetReplicas;

    @Column(name = "final_replicas")
    private Integer finalReplicas;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", nullable = false, length = 30)
    private ScalingTriggerType triggerType;

    @Column(name = "decision_reason", length = 1000)
    private String decisionReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ScalingOperationStatus status;

    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    public ScalingEvent() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }

    public Long getWebsiteId() { return websiteId; }
    public void setWebsiteId(Long websiteId) { this.websiteId = websiteId; }

    public Integer getPreviousReplicas() { return previousReplicas; }
    public void setPreviousReplicas(Integer previousReplicas) { this.previousReplicas = previousReplicas; }

    public Integer getTargetReplicas() { return targetReplicas; }
    public void setTargetReplicas(Integer targetReplicas) { this.targetReplicas = targetReplicas; }

    public Integer getFinalReplicas() { return finalReplicas; }
    public void setFinalReplicas(Integer finalReplicas) { this.finalReplicas = finalReplicas; }

    public ScalingTriggerType getTriggerType() { return triggerType; }
    public void setTriggerType(ScalingTriggerType triggerType) { this.triggerType = triggerType; }

    public String getDecisionReason() { return decisionReason; }
    public void setDecisionReason(String decisionReason) { this.decisionReason = decisionReason; }

    public ScalingOperationStatus getStatus() { return status; }
    public void setStatus(ScalingOperationStatus status) { this.status = status; }

    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long id;
        private Long tenantId;
        private Long websiteId;
        private Integer previousReplicas;
        private Integer targetReplicas;
        private Integer finalReplicas;
        private ScalingTriggerType triggerType;
        private String decisionReason;
        private ScalingOperationStatus status;
        private String failureReason;
        private Instant createdAt;
        private Instant completedAt;

        public Builder id(Long id) { this.id = id; return this; }
        public Builder tenantId(Long tenantId) { this.tenantId = tenantId; return this; }
        public Builder websiteId(Long websiteId) { this.websiteId = websiteId; return this; }
        public Builder previousReplicas(Integer previousReplicas) { this.previousReplicas = previousReplicas; return this; }
        public Builder targetReplicas(Integer targetReplicas) { this.targetReplicas = targetReplicas; return this; }
        public Builder finalReplicas(Integer finalReplicas) { this.finalReplicas = finalReplicas; return this; }
        public Builder triggerType(ScalingTriggerType triggerType) { this.triggerType = triggerType; return this; }
        public Builder decisionReason(String decisionReason) { this.decisionReason = decisionReason; return this; }
        public Builder status(ScalingOperationStatus status) { this.status = status; return this; }
        public Builder failureReason(String failureReason) { this.failureReason = failureReason; return this; }
        public Builder createdAt(Instant createdAt) { this.createdAt = createdAt; return this; }
        public Builder completedAt(Instant completedAt) { this.completedAt = completedAt; return this; }

        public ScalingEvent build() {
            ScalingEvent event = new ScalingEvent();
            event.setId(id);
            event.setTenantId(tenantId);
            event.setWebsiteId(websiteId);
            event.setPreviousReplicas(previousReplicas);
            event.setTargetReplicas(targetReplicas);
            event.setFinalReplicas(finalReplicas);
            event.setTriggerType(triggerType);
            event.setDecisionReason(decisionReason);
            event.setStatus(status);
            event.setFailureReason(failureReason);
            event.setCreatedAt(createdAt != null ? createdAt : Instant.now());
            event.setCompletedAt(completedAt);
            return event;
        }
    }
}
