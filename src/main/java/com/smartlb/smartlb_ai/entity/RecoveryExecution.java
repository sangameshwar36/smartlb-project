package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.RecoveryActionType;
import com.smartlb.smartlb_ai.enums.RecoveryStatus;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * Historical record of an automated or triggered self-healing recovery execution.
 */
@Entity
@Table(
    name = "recovery_executions",
    indexes = {
        @Index(name = "idx_recovery_website_id", columnList = "website_id"),
        @Index(name = "idx_recovery_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_recovery_status", columnList = "status"),
        @Index(name = "idx_recovery_started_at", columnList = "started_at")
    }
)
public class RecoveryExecution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "incident_id")
    private Long incidentId;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "website_id", nullable = false)
    private Long websiteId;

    @Column(name = "backend_id")
    private Long backendId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 30)
    private RecoveryActionType actionType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private RecoveryStatus status = RecoveryStatus.REQUESTED;

    @Column(name = "reason", length = 1000)
    private String reason;

    @Column(name = "execution_details", length = 1000)
    private String executionDetails;

    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    public RecoveryExecution() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getIncidentId() { return incidentId; }
    public void setIncidentId(Long incidentId) { this.incidentId = incidentId; }

    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }

    public Long getWebsiteId() { return websiteId; }
    public void setWebsiteId(Long websiteId) { this.websiteId = websiteId; }

    public Long getBackendId() { return backendId; }
    public void setBackendId(Long backendId) { this.backendId = backendId; }

    public RecoveryActionType getActionType() { return actionType; }
    public void setActionType(RecoveryActionType actionType) { this.actionType = actionType; }

    public RecoveryStatus getStatus() { return status; }
    public void setStatus(RecoveryStatus status) { this.status = status; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getExecutionDetails() { return executionDetails; }
    public void setExecutionDetails(String executionDetails) { this.executionDetails = executionDetails; }

    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }

    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }

    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }

    @PrePersist
    protected void onCreate() {
        if (this.startedAt == null) {
            this.startedAt = Instant.now();
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long id;
        private Long incidentId;
        private Long tenantId;
        private Long websiteId;
        private Long backendId;
        private RecoveryActionType actionType;
        private RecoveryStatus status = RecoveryStatus.REQUESTED;
        private String reason;
        private String executionDetails;
        private String failureReason;
        private Instant startedAt;
        private Instant completedAt;

        public Builder id(Long id) { this.id = id; return this; }
        public Builder incidentId(Long incidentId) { this.incidentId = incidentId; return this; }
        public Builder tenantId(Long tenantId) { this.tenantId = tenantId; return this; }
        public Builder websiteId(Long websiteId) { this.websiteId = websiteId; return this; }
        public Builder backendId(Long backendId) { this.backendId = backendId; return this; }
        public Builder actionType(RecoveryActionType actionType) { this.actionType = actionType; return this; }
        public Builder status(RecoveryStatus status) { this.status = status; return this; }
        public Builder reason(String reason) { this.reason = reason; return this; }
        public Builder executionDetails(String executionDetails) { this.executionDetails = executionDetails; return this; }
        public Builder failureReason(String failureReason) { this.failureReason = failureReason; return this; }
        public Builder startedAt(Instant startedAt) { this.startedAt = startedAt; return this; }
        public Builder completedAt(Instant completedAt) { this.completedAt = completedAt; return this; }

        public RecoveryExecution build() {
            RecoveryExecution rec = new RecoveryExecution();
            rec.setId(id);
            rec.setIncidentId(incidentId);
            rec.setTenantId(tenantId);
            rec.setWebsiteId(websiteId);
            rec.setBackendId(backendId);
            rec.setActionType(actionType);
            rec.setStatus(status != null ? status : RecoveryStatus.REQUESTED);
            rec.setReason(reason);
            rec.setExecutionDetails(executionDetails);
            rec.setFailureReason(failureReason);
            rec.setStartedAt(startedAt != null ? startedAt : Instant.now());
            rec.setCompletedAt(completedAt);
            return rec;
        }
    }
}
