package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.DomainStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Represents a customer-owned domain or subdomain mapped to a specific website
 * for traffic ingress.
 * Enforces domain ownership verification, TLS certificate lifecycle, and
 * cross-tenant takeover prevention.
 */
@Entity
@Table(name = "custom_domains", indexes = {
        @Index(name = "idx_custom_domains_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_custom_domains_website_id", columnList = "website_id"),
        @Index(name = "idx_custom_domains_domain", columnList = "domain"),
        @Index(name = "idx_custom_domains_domain_status", columnList = "domain, status")
}, uniqueConstraints = {
        @UniqueConstraint(name = "uk_custom_domains_domain", columnNames = { "domain" })
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomDomain {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false, updatable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "website_id", nullable = false)
    private Website website;

    /**
     * Customer custom domain (e.g. shop.example.com), normalized lowercase.
     */
    @Column(name = "domain", nullable = false, unique = true, length = 255)
    private String domain;

    /**
     * Unique verification token for TXT or CNAME challenge.
     */
    @Column(name = "verification_token", nullable = false, length = 128)
    private String verificationToken;

    @Column(name = "verification_method", nullable = false, length = 32)
    @Builder.Default
    private String verificationMethod = "DNS_TXT";

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    @Builder.Default
    private DomainStatus status = DomainStatus.PENDING_VERIFICATION;

    @Column(name = "dns_target", length = 255)
    private String dnsTarget;

    @Column(name = "certificate_arn", length = 255)
    private String certificateArn;

    @Column(name = "ssl_enabled", nullable = false)
    @Builder.Default
    private boolean sslEnabled = false;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "activated_at")
    private Instant activatedAt;

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.domain != null) {
            this.domain = this.domain.toLowerCase().trim();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
        if (this.domain != null) {
            this.domain = this.domain.toLowerCase().trim();
        }
    }
}
