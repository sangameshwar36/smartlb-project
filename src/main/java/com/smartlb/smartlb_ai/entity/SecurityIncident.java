package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.SecurityIncidentStatus;
import com.smartlb.smartlb_ai.enums.SecuritySeverity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Enterprise security incident tracking investigations, containment actions,
 * and audit resolution.
 */
@Entity
@Table(name = "security_incidents", indexes = {
        @Index(name = "idx_sec_incidents_number", columnList = "incident_number", unique = true),
        @Index(name = "idx_sec_incidents_status", columnList = "status"),
        @Index(name = "idx_sec_incidents_severity", columnList = "severity"),
        @Index(name = "idx_sec_incidents_created", columnList = "created_at")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SecurityIncident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "incident_number", nullable = false, unique = true, length = 60)
    private String incidentNumber;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", nullable = false, length = 1500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 20)
    private SecuritySeverity severity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 25)
    @Builder.Default
    private SecurityIncidentStatus status = SecurityIncidentStatus.OPEN;

    @Column(name = "tenant_id")
    private Long tenantId;

    @Column(name = "affected_resource", length = 200)
    private String affectedResource;

    @Column(name = "assigned_investigator", length = 100)
    private String assignedInvestigator;

    @Column(name = "actions_taken", length = 2000)
    private String actionsTaken;

    @Column(name = "resolution_notes", length = 2000)
    private String resolutionNotes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
