package com.smartlb.smartlb_ai.dto.iam;

import com.smartlb.smartlb_ai.enums.SsoProtocol;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload for configuring or updating a tenant's Enterprise Identity Provider.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IdentityProviderConfigRequest {
    private SsoProtocol protocol;
    private String corporateEmailDomain;
    private String displayName;
    @Builder.Default
    private Boolean enabled = Boolean.TRUE;
    @Builder.Default
    private Boolean jitProvisioningEnabled = Boolean.TRUE;

    // OIDC fields
    private String issuerUrl;
    private String clientId;
    private String clientSecret;
    private String authorizationEndpoint;
    private String tokenEndpoint;
    private String jwksUri;

    // SAML 2.0 fields
    private String entityId;
    private String ssoUrl;
    private String x509Certificate;
    private String acsUrl;

    // Group-to-role mappings
    private String groupRoleMappingsJson;
}
