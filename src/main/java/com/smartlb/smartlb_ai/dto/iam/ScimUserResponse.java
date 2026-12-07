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
public class ScimUserResponse {

    @Builder.Default
    private List<String> schemas = Collections.singletonList("urn:ietf:params:scim:schemas:core:2.0:User");

    private String id;
    private String userName;
    private Name name;
    private List<Email> emails;
    private boolean active;
    private Meta meta;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Name {
        private String formatted;
        private String familyName;
        private String givenName;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Email {
        private String value;
        private String type;
        private boolean primary;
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
