package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.TenantStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Tenant entity.
 *
 * <p>A tenant represents a customer organisation on the SmartLB-AI platform.
 * All tenant-scoped resources (websites, backend servers, etc.) will reference
 * this entity in subsequent phases.
 *
 * <p>Data isolation is logical: all tenants share the same PostgreSQL database,
 * but every resource is tagged with a tenant FK so cross-tenant access can be
 * enforced at the service layer.
 */
@Entity
@Table(
    name = "tenants",
    indexes = {
        @Index(name = "idx_tenants_slug", columnList = "slug")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Tenant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    /**
     * URL-safe unique identifier for the tenant.
     * Must match pattern: lowercase letters, digits, and hyphens only.
     */
    @Column(name = "slug", nullable = false, unique = true, length = 100)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private TenantStatus status = TenantStatus.ACTIVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * Membership records linking this tenant to its users.
     * Fetched lazily to avoid unintended loading of large sets.
     */
    @OneToMany(mappedBy = "tenant", cascade = CascadeType.ALL, fetch = FetchType.LAZY, orphanRemoval = true)
    @Builder.Default
    private List<TenantMembership> memberships = new ArrayList<>();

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
