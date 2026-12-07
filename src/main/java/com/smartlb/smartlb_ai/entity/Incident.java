package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.AnomalyCategory;
import com.smartlb.smartlb_ai.enums.AnomalySeverity;
import com.smartlb.smartlb_ai.enums.IncidentStatus;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * Operational incident representing an actionable alert requiring mitigation,
 * acknowledgment, or automated self-healing.
 */
@Entity
@Table(
    name = "incidents",
    indexes = {
        @Index(name = "idx_incidents_website_id", columnList = "website_id"),
        @Index(name = "idx_incidents_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_incidents_status", columnList = "status"),
        @Index(name = "idx_incidents_severity", columnList = "severity"),
        @Index(name = "idx_incidents_created_at", columnList = "created_at")
    }
)
public class Incident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "website_id", nullable = false)
    private Long websiteId;

    @Column(name = "backend_id")
    private Long backendId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 30)
    private AnomalyCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 20)
    private AnomalySeverity severity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private IncidentStatus status = IncidentStatus.OPEN;

    @Column(name = "title", nullable = false, length = 250)
    private String title;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "acknowledged_by", length = 100)
    private String acknowledgedBy;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @Column(name = "resolved_by", length = 100)
    private String resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolution_notes", length = 1000)
    private String resolutionNotes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Incident() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }

    public Long getWebsiteId() { return websiteId; }
    public void setWebsiteId(Long websiteId) { this.websiteId = websiteId; }

    public Long getBackendId() { return backendId; }
    public void setBackendId(Long backendId) { this.backendId = backendId; }

    public AnomalyCategory getCategory() { return category; }
    public void setCategory(AnomalyCategory category) { this.category = category; }

    public AnomalySeverity getSeverity() { return severity; }
    public void setSeverity(AnomalySeverity severity) { this.severity = severity; }

    public IncidentStatus getStatus() { return status; }
    public void setStatus(IncidentStatus status) { this.status = status; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getAcknowledgedBy() { return acknowledgedBy; }
    public void setAcknowledgedBy(String acknowledgedBy) { this.acknowledgedBy = acknowledgedBy; }

    public Instant getAcknowledgedAt() { return acknowledgedAt; }
    public void setAcknowledgedAt(Instant acknowledgedAt) { this.acknowledgedAt = acknowledgedAt; }

    public String getResolvedBy() { return resolvedBy; }
    public void setResolvedBy(String resolvedBy) { this.resolvedBy = resolvedBy; }

    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }

    public String getResolutionNotes() { return resolutionNotes; }
    public void setResolutionNotes(String resolutionNotes) { this.resolutionNotes = resolutionNotes; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public void investigate(String investigator) {
        this.status = IncidentStatus.INVESTIGATING;
        if (investigator != null) {
            this.acknowledgedBy = investigator;
            this.acknowledgedAt = Instant.now();
        }
        this.updatedAt = Instant.now();
    }

    public void contain(String mitigationNotes) {
        this.status = IncidentStatus.CONTAINED;
        if (mitigationNotes != null && !mitigationNotes.isBlank()) {
            this.description = (this.description != null ? this.description + "\n" : "") + "[CONTAINMENT] " + mitigationNotes;
        }
        this.updatedAt = Instant.now();
    }

    public void close() {
        this.status = IncidentStatus.CLOSED;
        this.updatedAt = Instant.now();
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long id;
        private Long tenantId;
        private Long websiteId;
        private Long backendId;
        private AnomalyCategory category;
        private AnomalySeverity severity;
        private IncidentStatus status = IncidentStatus.OPEN;
        private String title;
        private String description;
        private String acknowledgedBy;
        private Instant acknowledgedAt;
        private String resolvedBy;
        private Instant resolvedAt;
        private String resolutionNotes;
        private Instant createdAt;
        private Instant updatedAt;

        public Builder id(Long id) { this.id = id; return this; }
        public Builder tenantId(Long tenantId) { this.tenantId = tenantId; return this; }
        public Builder websiteId(Long websiteId) { this.websiteId = websiteId; return this; }
        public Builder backendId(Long backendId) { this.backendId = backendId; return this; }
        public Builder category(AnomalyCategory category) { this.category = category; return this; }
        public Builder severity(AnomalySeverity severity) { this.severity = severity; return this; }
        public Builder status(IncidentStatus status) { this.status = status; return this; }
        public Builder title(String title) { this.title = title; return this; }
        public Builder description(String description) { this.description = description; return this; }
        public Builder acknowledgedBy(String acknowledgedBy) { this.acknowledgedBy = acknowledgedBy; return this; }
        public Builder acknowledgedAt(Instant acknowledgedAt) { this.acknowledgedAt = acknowledgedAt; return this; }
        public Builder resolvedBy(String resolvedBy) { this.resolvedBy = resolvedBy; return this; }
        public Builder resolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; return this; }
        public Builder resolutionNotes(String resolutionNotes) { this.resolutionNotes = resolutionNotes; return this; }
        public Builder createdAt(Instant createdAt) { this.createdAt = createdAt; return this; }
        public Builder updatedAt(Instant updatedAt) { this.updatedAt = updatedAt; return this; }

        public Incident build() {
            Incident inc = new Incident();
            inc.setId(id);
            inc.setTenantId(tenantId);
            inc.setWebsiteId(websiteId);
            inc.setBackendId(backendId);
            inc.setCategory(category);
            inc.setSeverity(severity);
            inc.setStatus(status != null ? status : IncidentStatus.OPEN);
            inc.setTitle(title);
            inc.setDescription(description);
            inc.setAcknowledgedBy(acknowledgedBy);
            inc.setAcknowledgedAt(acknowledgedAt);
            inc.setResolvedBy(resolvedBy);
            inc.setResolvedAt(resolvedAt);
            inc.setResolutionNotes(resolutionNotes);
            Instant now = Instant.now();
            inc.setCreatedAt(createdAt != null ? createdAt : now);
            inc.setUpdatedAt(updatedAt != null ? updatedAt : now);
            return inc;
        }
    }
}
