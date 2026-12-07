package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.HealthStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Historical audit log of backend server operational health state transitions.
 */
@Entity
@Table(
    name = "health_transition_events",
    indexes = {
        @Index(name = "idx_health_events_tenant_time", columnList = "tenant_id, timestamp"),
        @Index(name = "idx_health_events_backend_time", columnList = "backend_id, timestamp")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HealthTransitionEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "website_id", nullable = false)
    private Long websiteId;

    @Column(name = "backend_id", nullable = false)
    private Long backendId;

    @Column(name = "backend_name", nullable = false, length = 150)
    private String backendName;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", nullable = false, length = 20)
    private HealthStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 20)
    private HealthStatus newStatus;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "timestamp", nullable = false)
    private Instant timestamp;

    @PrePersist
    protected void onCreate() {
        if (timestamp == null) {
            timestamp = Instant.now();
        }
    }
}
