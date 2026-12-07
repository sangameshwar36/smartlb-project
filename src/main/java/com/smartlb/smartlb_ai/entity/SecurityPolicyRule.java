package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.SecurityPolicyScope;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
    name = "security_policy_rules",
    indexes = {
        @Index(name = "idx_sec_policy_uuid", columnList = "policy_uuid"),
        @Index(name = "idx_sec_policy_scope", columnList = "scope, scope_id")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SecurityPolicyRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "policy_uuid", nullable = false, unique = true, length = 100)
    private String policyUuid;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 30)
    private SecurityPolicyScope scope; // PLATFORM, TENANT, WEBSITE

    @Column(name = "scope_id")
    private Long scopeId; // tenantId or websiteId (null for PLATFORM)

    @Column(name = "policy_name", nullable = false, length = 150)
    private String policyName;

    @Column(name = "version", nullable = false)
    @Builder.Default
    private int version = 1;

    @Column(name = "mfa_required", nullable = false)
    @Builder.Default
    private boolean mfaRequired = false;

    @Column(name = "max_session_duration_minutes", nullable = false)
    @Builder.Default
    private int maxSessionDurationMinutes = 1440; // 24 hours

    @Column(name = "max_failed_logins_before_lockout", nullable = false)
    @Builder.Default
    private int maxFailedLoginsBeforeLockout = 5;

    @Column(name = "lockout_duration_minutes", nullable = false)
    @Builder.Default
    private int lockoutDurationMinutes = 15;

    @Column(name = "strict_ip_restrictions_enabled", nullable = false)
    @Builder.Default
    private boolean strictIpRestrictionsEnabled = false;

    @Column(name = "allowed_cidrs_json", length = 2000)
    private String allowedCidrsJson; // JSON array of allowed CIDRs

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", length = 100)
    private String updatedBy;

    @PrePersist
    @PreUpdate
    public void onSave() {
        this.updatedAt = Instant.now();
    }
}

