package com.smartlb.smartlb_ai.dto.iac;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DeclarativeManifestDto {

    @Builder.Default
    private String version = "smartlb.ai/v1alpha1";

    @Builder.Default
    private String kind = "TenantConfiguration";

    private Metadata metadata;
    private Spec spec;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Metadata {
        private Long tenantId;
        private String name;
        private String exportedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Spec {
        @Builder.Default
        private List<WebsiteSpecDto> websites = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class WebsiteSpecDto {
        private String name;
        private String domain;
        @Builder.Default
        private String status = "ACTIVE";
        private StreamingProtocolsDto streamingProtocols;
        private RoutingPolicySpecDto routingPolicy;
        @Builder.Default
        private List<BackendSpecDto> backends = new ArrayList<>();
        @Builder.Default
        private List<EdgeRuleSpecDto> edgeRules = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class StreamingProtocolsDto {
        @Builder.Default
        private boolean allowWebSockets = true;
        @Builder.Default
        private boolean allowSseStreaming = true;
        @Builder.Default
        private boolean allowGrpcHttp2 = true;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class RoutingPolicySpecDto {
        @Builder.Default
        private String algorithm = "ROUND_ROBIN";
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class BackendSpecDto {
        private String name;
        private String host;
        private int port;
        @Builder.Default
        private int weight = 100;
        @Builder.Default
        private boolean enabled = true;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class EdgeRuleSpecDto {
        private String name;
        private String pathPattern;
        @Builder.Default
        private String matchType = "PREFIX";
        @Builder.Default
        private String action = "RATE_LIMIT";
        @Builder.Default
        private Double rateLimitRps = 50.0;
        @Builder.Default
        private Integer rateLimitBurst = 100;
        @Builder.Default
        private int priority = 100;
        @Builder.Default
        private boolean enabled = true;
    }
}
