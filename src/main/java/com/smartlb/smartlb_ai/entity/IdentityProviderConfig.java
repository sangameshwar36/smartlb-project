package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.SsoProtocol;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Per-tenant Enterprise Identity Provider configuration for SAML 2.0 and OIDC federated SSO.
 */
@Entity
@Table(
    name = "identity_provider_configs",
    indexes = {
        @Index(name = "idx_idp_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_idp_domain", columnList = "corporate_email_domain")
    },
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_idp_tenant", columnNames = {"tenant_id"}),
        @UniqueConstraint(name = "uk_idp_domain", columnNames = {"corporate_email_domain"})
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IdentityProviderConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "protocol", nullable = false, length = 20)
    private SsoProtocol protocol;

    @Column(name = "corporate_email_domain", nullable = false, length = 100)
    private String corporateEmailDomain; // e.g. "acmecorp.com"

    @Column(name = "display_name", length = 150)
    private String displayName; // e.g. "Acme Corp Okta SSO"

    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private boolean enabled = true;

    @Column(name = "jit_provisioning_enabled", nullable = false)
    @Builder.Default
    private boolean jitProvisioningEnabled = true;

    // --- OIDC Configuration ---
    @Column(name = "issuer_url", length = 255)
    private String issuerUrl;

    @Column(name = "client_id", length = 200)
    private String clientId;

    @Column(name = "encrypted_client_secret", length = 500)
    private String encryptedClientSecret;

    @Column(name = "authorization_endpoint", length = 255)
    private String authorizationEndpoint;

    @Column(name = "token_endpoint", length = 255)
    private String tokenEndpoint;

    @Column(name = "jwks_uri", length = 255)
    private String jwksUri;

    // --- SAML 2.0 Configuration ---
    @Column(name = "entity_id", length = 255)
    private String entityId; // IdP Entity ID / Issuer

    @Column(name = "sso_url", length = 255)
    private String ssoUrl; // IdP SSO Login URL

    @Column(name = "x509_certificate", length = 3000)
    private String x509Certificate; // IdP Signing Certificate

    @Column(name = "acs_url", length = 255)
    private String acsUrl; // SP Assertion Consumer Service URL

    // --- Group & Role Mapping ---
    @Column(name = "group_role_mappings_json", length = 1500)
    private String groupRoleMappingsJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.corporateEmailDomain != null) {
            this.corporateEmailDomain = this.corporateEmailDomain.trim().toLowerCase();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
        if (this.corporateEmailDomain != null) {
            this.corporateEmailDomain = this.corporateEmailDomain.trim().toLowerCase();
        }
    }
}
