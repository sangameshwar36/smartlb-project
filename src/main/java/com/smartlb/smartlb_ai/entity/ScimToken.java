package com.smartlb.smartlb_ai.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Tenant-scoped SCIM 2.0 API Bearer Token for automated user and group provisioning.
 */
@Entity
@Table(
    name = "scim_tokens",
    indexes = {
        @Index(name = "idx_scim_tokens_tenant", columnList = "tenant_id"),
        @Index(name = "idx_scim_tokens_hash", columnList = "token_hash")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScimToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "token_prefix", nullable = false, length = 32)
    private String tokenPrefix;

    @Column(name = "token_hash", nullable = false, length = 128, unique = true)
    private String tokenHash;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
    }
}
