package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.ThreatSeverity;
import com.smartlb.smartlb_ai.enums.WafActionMode;
import com.smartlb.smartlb_ai.enums.WafRuleType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
    name = "waf_security_rules",
    indexes = {
        @Index(name = "idx_waf_rule_id", columnList = "rule_id"),
        @Index(name = "idx_waf_rule_type", columnList = "rule_type"),
        @Index(name = "idx_waf_enabled", columnList = "enabled")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WafSecurityRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rule_id", nullable = false, unique = true, length = 50)
    private String ruleId; // e.g. CRS-942100

    @Enumerated(EnumType.STRING)
    @Column(name = "rule_type", nullable = false, length = 50)
    private WafRuleType ruleType;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "pattern_regex", nullable = false, length = 500)
    private String patternRegex;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_mode", nullable = false, length = 30)
    private WafActionMode actionMode; // DETECTION, BLOCKING, DISABLED

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 30)
    private ThreatSeverity severity;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}

