package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.IpRuleAction;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
    name = "ip_access_rules",
    indexes = {
        @Index(name = "idx_ip_rule_tenant", columnList = "tenant_id"),
        @Index(name = "idx_ip_rule_cidr", columnList = "cidr_block"),
        @Index(name = "idx_ip_rule_action", columnList = "action"),
        @Index(name = "idx_ip_rule_active", columnList = "active")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IpAccessRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rule_uuid", nullable = false, unique = true, length = 100)
    private String ruleUuid;

    @Column(name = "tenant_id")
    private Long tenantId; // null = platform-wide

    @Column(name = "website_id")
    private Long websiteId; // null = all websites for tenant

    @Column(name = "cidr_block", nullable = false, length = 60)
    private String cidrBlock; // e.g. 192.168.1.0/24 or 198.51.100.4/32

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 20)
    private IpRuleAction action; // ALLOW, DENY

    @Column(name = "description", length = 255)
    private String description;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at")
    private Instant expiresAt; // null = permanent

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}

