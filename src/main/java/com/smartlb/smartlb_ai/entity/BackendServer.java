package com.smartlb.smartlb_ai.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Backend server representing an upstream service instance registered under a website.
 *
 * <p>Phase 2 manages administrative status (enabled/disabled). Actual health-checking
 * is deferred to later phases.
 */
@Entity
@Table(
    name = "backend_servers",
    indexes = {
        @Index(name = "idx_servers_website_id", columnList = "website_id"),
        @Index(name = "idx_servers_website_enabled", columnList = "website_id, enabled")
    },
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_servers_website_host_port", columnNames = {"website_id", "host", "port"})
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BackendServer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "website_id", nullable = false, updatable = false)
    private Website website;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "host", nullable = false, length = 255)
    private String host;

    @Column(name = "port", nullable = false)
    private Integer port;

    @Column(name = "weight", nullable = false)
    @Builder.Default
    private Integer weight = 1;

    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private boolean enabled = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "health_status", nullable = false, length = 20)
    @Builder.Default
    private com.smartlb.smartlb_ai.enums.HealthStatus healthStatus = com.smartlb.smartlb_ai.enums.HealthStatus.UNKNOWN;

    @Column(name = "last_health_check_at")
    private Instant lastHealthCheckAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.host != null) {
            this.host = this.host.toLowerCase().trim();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
        if (this.host != null) {
            this.host = this.host.toLowerCase().trim();
        }
    }
}
