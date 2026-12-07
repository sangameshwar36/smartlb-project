package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.ApiKeyScope;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Programmatic API key credentials for tenant automated integrations.
 * Plaintext keys are never persisted; only the SHA-256 hash is stored.
 */
@Entity
@Table(
    name = "api_keys",
    indexes = {
        @Index(name = "idx_api_keys_hash", columnList = "key_hash", unique = true),
        @Index(name = "idx_api_keys_tenant", columnList = "tenant_id"),
        @Index(name = "idx_api_keys_prefix", columnList = "key_prefix"),
        @Index(name = "idx_api_keys_revoked", columnList = "is_revoked")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApiKey {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", length = 255)
    private String description;

    @Column(name = "key_prefix", nullable = false, length = 24)
    private String keyPrefix;

    @Column(name = "key_hash", nullable = false, unique = true, length = 64)
    private String keyHash;

    @Column(name = "scopes", nullable = false, length = 500)
    private String scopes;

    @Column(name = "rate_limit_rps")
    private Double rateLimitRps;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "is_revoked", nullable = false)
    @Builder.Default
    private boolean revoked = false;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public Set<ApiKeyScope> getScopeSet() {
        if (scopes == null || scopes.isBlank()) {
            return Collections.emptySet();
        }
        return Arrays.stream(scopes.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .map(ApiKeyScope::valueOf)
            .collect(Collectors.toSet());
    }

    public void setScopeSet(Set<ApiKeyScope> scopeSet) {
        if (scopeSet == null || scopeSet.isEmpty()) {
            this.scopes = "";
        } else {
            this.scopes = scopeSet.stream()
                .map(Enum::name)
                .collect(Collectors.joining(","));
        }
    }

    public boolean hasScope(ApiKeyScope scope) {
        return getScopeSet().contains(scope);
    }

    public boolean isExpired() {
        return expiresAt != null && Instant.now().isAfter(expiresAt);
    }

    public boolean isValid() {
        return !revoked && !isExpired();
    }
}

