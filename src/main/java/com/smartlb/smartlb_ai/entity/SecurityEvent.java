package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.SecurityEventType;
import com.smartlb.smartlb_ai.enums.SecuritySeverity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Tracks detected security anomalies, authentication failures, and potential
 * threat signals.
 */
@Entity
@Table(name = "security_events", indexes = {
        @Index(name = "idx_security_events_timestamp", columnList = "timestamp"),
        @Index(name = "idx_security_events_severity", columnList = "severity"),
        @Index(name = "idx_security_events_type", columnList = "event_type"),
        @Index(name = "idx_security_events_ip", columnList = "source_ip"),
        @Index(name = "idx_security_events_resolved", columnList = "resolved")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SecurityEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "timestamp", nullable = false, updatable = false)
    private Instant timestamp;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 50)
    private SecurityEventType eventType;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 20)
    private SecuritySeverity severity;

    @Column(name = "source_ip", length = 64)
    private String sourceIp;

    @Column(name = "actor_email", length = 150)
    private String actorEmail;

    @Column(name = "tenant_id")
    private Long tenantId;

    @Column(name = "details", nullable = false, length = 1000)
    private String details;

    @Column(name = "resolved", nullable = false)
    @Builder.Default
    private boolean resolved = false;

    @Column(name = "resolved_by", length = 100)
    private String resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @PrePersist
    protected void onCreate() {
        if (this.timestamp == null) {
            this.timestamp = Instant.now();
        }
    }
}
