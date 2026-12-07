package com.smartlb.smartlb_ai.dto.edgerule;

import com.smartlb.smartlb_ai.enums.EdgeRuleAction;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EdgeRuleRequest {
    private String name;
    private String description;
    @Builder.Default
    private Integer priority = 100;
    @Builder.Default
    private Boolean enabled = Boolean.TRUE;

    public boolean isEnabled() {
        return enabled == null || enabled;
    }

    // Match conditions
    private String pathPattern;
    private String pathMatchType; // PREFIX, EXACT, REGEX
    private String httpMethod; // ALL, GET, POST, etc.
    private String headerName;
    private String headerPattern;
    private String queryParamName;
    private String queryParamPattern;
    private String ipCidr;
    private String geoCountry;

    // Actions
    private EdgeRuleAction action;
    private Integer blockStatusCode;
    private String blockResponseBody;
    private Double rateLimitRps;
    private Integer rateLimitBurst;
    private String transformAddHeadersJson;
    private String transformRemoveHeaders;
    private String transformRewritePath;
}
