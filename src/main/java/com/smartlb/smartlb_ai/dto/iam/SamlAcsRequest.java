package com.smartlb.smartlb_ai.dto.iam;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * SAML 2.0 Assertion Consumer Service (ACS) payload.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SamlAcsRequest {
    private String samlResponse;
    private String relayState;
}
