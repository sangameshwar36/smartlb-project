package com.smartlb.smartlb_ai.dto.iam;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Collections;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ScimGroupResponse {

    @Builder.Default
    private List<String> schemas = Collections.singletonList("urn:ietf:params:scim:schemas:core:2.0:Group");

    private String id;
    private String displayName;
    private List<Member> members;
    private Meta meta;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Member {
        private String value;
        private String display;
        private String $ref;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Meta {
        private String resourceType;
        private String created;
        private String lastModified;
        private String location;
    }
}
