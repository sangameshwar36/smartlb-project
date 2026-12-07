package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.PolicyCategory;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Enterprise security policy specifying versioned rules for auth, access,
 * retention, and infrastructure.
 */
@Entity
@Table(name = "security_policies", indexes = {
        @Index(name = "idx_security_policies_key", columnList = "policy_key", unique = true),
        @Index(name = "idx_security_policies_category", columnList = "category"),
        @Index(name = "idx_security_policies_active", columnList = "is_active")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SecurityPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "policy_key", nullable = false, unique = true, length = 60)
    private String policyKey;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 30)
    private PolicyCategory category;

    @Column(name = "version", nullable = false)
    @Builder.Default
    private int version = 1;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "configuration_json", length = 2000)
    private String configurationJson;

    @Column(name = "owner", nullable = false, length = 100)
    private String owner;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private boolean isActive = true;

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
