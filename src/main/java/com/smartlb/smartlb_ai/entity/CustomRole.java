package com.smartlb.smartlb_ai.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

/**
 * Tenant-scoped Custom Role for Granular Role-Based Access Control (RBAC).
 */
@Entity
@Table(
    name = "custom_roles",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_tenant_role_name",
            columnNames = {"tenant_id", "name"}
        )
    },
    indexes = {
        @Index(name = "idx_custom_roles_tenant", columnList = "tenant_id")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomRole {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "name", nullable = false, length = 64)
    private String name;

    @Column(name = "description", length = 255)
    private String description;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
        name = "custom_role_permissions",
        joinColumns = @JoinColumn(name = "role_id")
    )
    @Column(name = "permission", nullable = false, length = 64)
    @Builder.Default
    private Set<String> permissions = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.permissions == null) {
            this.permissions = new HashSet<>();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
