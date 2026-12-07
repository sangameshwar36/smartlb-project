package com.smartlb.smartlb_ai.dto.iam;

import com.smartlb.smartlb_ai.enums.SsoProtocol;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Public response representing a tenant's Enterprise Identity Provider configuration.
 * Client secrets and private cryptographic keys are strictly masked / never returned.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IdentityProviderConfigResponse {
    private Long id;
    private Long tenantId;
    private SsoProtocol protocol;
    private String corporateEmailDomain;
    private String displayName;
    private boolean enabled;
    private boolean jitProvisioningEnabled;

    // OIDC fields (masked secret)
    private String issuerUrl;
    private String clientId;
    private boolean hasClientSecret;
    private String authorizationEndpoint;
    private String tokenEndpoint;
    private String jwksUri;

    // SAML 2.0 fields
    private String entityId;
    private String ssoUrl;
    private boolean hasCertificate;
    private String acsUrl;
    private String spEntityId;
    private String spMetadataUrl;

    private String groupRoleMappingsJson;
    private Instant createdAt;
    private Instant updatedAt;
}
