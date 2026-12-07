package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Routing policy configuration associated with a website.
 *
 * <p>Phase 2 defines configuration persistence only; proxy algorithms execute in Phase 3+.
 */
@Entity
@Table(
    name = "routing_policies",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_routing_policies_website_id", columnNames = {"website_id"})
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoutingPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "website_id", nullable = false, unique = true, updatable = false)
    private Website website;

    @Enumerated(EnumType.STRING)
    @Column(name = "strategy", nullable = false, length = 30)
    @Builder.Default
    private RoutingStrategy strategy = RoutingStrategy.ROUND_ROBIN;

    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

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
