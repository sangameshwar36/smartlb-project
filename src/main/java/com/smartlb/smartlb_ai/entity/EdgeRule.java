package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.EdgeRuleAction;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Tenant- and website-scoped programmable L7 Edge Rule entity.
 * Evaluated in the reverse proxy data path prior to upstream routing.
 */
@Entity
@Table(name = "edge_rules", indexes = {
    @Index(name = "idx_edge_rules_website_priority", columnList = "website_id, priority, enabled"),
    @Index(name = "idx_edge_rules_tenant", columnList = "tenant_id")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EdgeRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "website_id", nullable = false)
    private Long websiteId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "priority", nullable = false)
    @Builder.Default
    private int priority = 100;

    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private boolean enabled = true;

    // --- Match Conditions ---

    @Column(name = "path_pattern", length = 255)
    private String pathPattern;

    @Column(name = "path_match_type", length = 20)
    @Builder.Default
    private String pathMatchType = "PREFIX"; // PREFIX, EXACT, REGEX

    @Column(name = "http_method", length = 10)
    @Builder.Default
    private String httpMethod = "ALL"; // ALL, GET, POST, PUT, DELETE, etc.

    @Column(name = "header_name", length = 100)
    private String headerName;

    @Column(name = "header_pattern", length = 255)
    private String headerPattern;

    @Column(name = "query_param_name", length = 100)
    private String queryParamName;

    @Column(name = "query_param_pattern", length = 255)
    private String queryParamPattern;

    @Column(name = "ip_cidr", length = 100)
    private String ipCidr; // Single IP e.g. 192.168.1.1 or CIDR 10.0.0.0/24

    @Column(name = "geo_country", length = 10)
    private String geoCountry; // ISO 2-letter e.g. US, CN, RU

    // --- Action Configurations ---

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 20)
    private EdgeRuleAction action;

    @Column(name = "block_status_code")
    @Builder.Default
    private Integer blockStatusCode = 403;

    @Column(name = "block_response_body", length = 1000)
    private String blockResponseBody;

    @Column(name = "rate_limit_rps")
    private Double rateLimitRps;

    @Column(name = "rate_limit_burst")
    private Integer rateLimitBurst;

    @Column(name = "transform_add_headers_json", length = 1000)
    private String transformAddHeadersJson; // JSON map of headers to add/override

    @Column(name = "transform_remove_headers", length = 500)
    private String transformRemoveHeaders; // Comma-separated header names

    @Column(name = "transform_rewrite_path", length = 255)
    private String transformRewritePath;

    // --- Telemetry & Lifecycle ---

    @Column(name = "hit_count", nullable = false)
    @Builder.Default
    private Long hitCount = 0L;

    @Column(name = "last_hit_at")
    private Instant lastHitAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
        if (hitCount == null) hitCount = 0L;
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }
}
