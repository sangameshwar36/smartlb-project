package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.MembershipRole;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Join entity between {@link User} and {@link Tenant}.
 *
 * <p>Records which user belongs to which tenant and with what role within
 * that tenant (OWNER or MEMBER). A single user can belong to multiple tenants.
 *
 * <p>Server-side checks must always verify this membership before
 * allowing access to any tenant-scoped resource.
 */
@Entity
@Table(
    name = "tenant_memberships",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_membership_user_tenant",
            columnNames = {"user_id", "tenant_id"}
        )
    },
    indexes = {
        @Index(name = "idx_membership_user_id", columnList = "user_id"),
        @Index(name = "idx_membership_tenant_id", columnList = "tenant_id")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TenantMembership {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    /**
     * The user's role within this specific tenant.
     * Does not affect the user's global platform role.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "membership_role", nullable = false, length = 20)
    private MembershipRole membershipRole;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "custom_role_id")
    private CustomRole customRole;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
    }
}
