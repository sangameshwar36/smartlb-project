package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Website entity representing an application managed under a specific tenant.
 *
 * <p>Lifecycle policy:
 * Deleting a website cascades and safely removes its associated backend servers
 * and routing policy, preventing orphaned records.
 */
@Entity
@Table(
    name = "websites",
    indexes = {
        @Index(name = "idx_websites_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_websites_domain", columnList = "domain")
    },
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_websites_domain", columnNames = {"domain"})
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Website {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false, updatable = false)
    private Tenant tenant;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    /**
     * Unique domain for load balancer routing. Stored lowercase.
     */
    @Column(name = "domain", nullable = false, unique = true, length = 255)
    private String domain;

    @Column(name = "description", length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private WebsiteStatus status = WebsiteStatus.ACTIVE;

    /**
     * Whether the tenant has proven control of {@link #domain} (DNS TXT challenge), or the
     * domain is exempt from verification. The reverse proxy only routes traffic for a
     * website's primary domain when this is true.
     *
     * <p>Rows that existed before verification was introduced default to true (grandfathered).
     * New websites created through {@code WebsiteService} or the declarative IaC sync set this
     * explicitly from {@code DomainOwnershipVerifier}.
     */
    @Column(name = "domain_verified", nullable = false)
    @org.hibernate.annotations.ColumnDefault("true")
    @Builder.Default
    private boolean domainVerified = true;

    /**
     * DNS TXT challenge value the tenant must publish at {@code _smartlb-challenge.<domain>}.
     */
    @Column(name = "verification_token", length = 100)
    private String verificationToken;

    @Column(name = "domain_verified_at")
    private Instant domainVerifiedAt;

    @Column(name = "allow_websockets", nullable = false)
    @Builder.Default
    private boolean allowWebSockets = true;

    @Column(name = "allow_sse_streaming", nullable = false)
    @Builder.Default
    private boolean allowSseStreaming = true;

    @Column(name = "allow_grpc_http2", nullable = false)
    @Builder.Default
    private boolean allowGrpcHttp2 = true;

    @Column(name = "max_concurrent_streams_per_tenant", nullable = false)
    @Builder.Default
    private int maxConcurrentStreamsPerTenant = 1000;

    @Column(name = "stream_idle_timeout_seconds", nullable = false)
    @Builder.Default
    private int streamIdleTimeoutSeconds = 300;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "website", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<BackendServer> servers = new ArrayList<>();

    @OneToOne(mappedBy = "website", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private RoutingPolicy routingPolicy;

    @OneToOne(mappedBy = "website", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private ScalingPolicy scalingPolicy;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.domain != null) {
            this.domain = this.domain.toLowerCase().trim();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
        if (this.domain != null) {
            this.domain = this.domain.toLowerCase().trim();
        }
    }
}
