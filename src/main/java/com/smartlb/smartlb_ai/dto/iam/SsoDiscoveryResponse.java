package com.smartlb.smartlb_ai.dto.iam;

import com.smartlb.smartlb_ai.enums.SsoProtocol;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response for corporate email domain discovery during enterprise login.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SsoDiscoveryResponse {
    private boolean ssoConfigured;
    private Long tenantId;
    private SsoProtocol protocol;
    private String displayName;
    private String corporateEmailDomain;
    private String authorizationUrl;
    private String samlSsoUrl;
}
