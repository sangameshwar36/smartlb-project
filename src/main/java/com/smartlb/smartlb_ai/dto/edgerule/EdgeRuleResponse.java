package com.smartlb.smartlb_ai.dto.edgerule;

import com.smartlb.smartlb_ai.enums.EdgeRuleAction;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EdgeRuleResponse {
    private Long id;
    private Long tenantId;
    private Long websiteId;
    private String name;
    private String description;
    private int priority;
    private boolean enabled;

    private String pathPattern;
    private String pathMatchType;
    private String httpMethod;
    private String headerName;
    private String headerPattern;
    private String queryParamName;
    private String queryParamPattern;
    private String ipCidr;
    private String geoCountry;

    private EdgeRuleAction action;
    private Integer blockStatusCode;
    private String blockResponseBody;
    private Double rateLimitRps;
    private Integer rateLimitBurst;
    private String transformAddHeadersJson;
    private String transformRemoveHeaders;
    private String transformRewritePath;

    private Long hitCount;
    private Instant lastHitAt;
    private Instant createdAt;
    private Instant updatedAt;
}
