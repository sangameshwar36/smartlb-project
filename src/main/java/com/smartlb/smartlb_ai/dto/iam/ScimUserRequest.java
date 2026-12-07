package com.smartlb.smartlb_ai.dto.iam;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ScimUserRequest {

    private List<String> schemas;
    private String userName; // email
    private Name name;
    private List<Email> emails;
    @Builder.Default
    private Boolean active = Boolean.TRUE;
    private List<GroupRef> groups;

    public boolean isActive() {
        return active == null || active;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Name {
        private String formatted;
        private String familyName;
        private String givenName;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Email {
        private String value;
        private String type;
        private boolean primary;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GroupRef {
        private String value;
        private String display;
    }
}
