package com.smartlb.smartlb_ai.service.observability;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("LogRedactionHelper Unit Tests")
class LogRedactionHelperTest {

    @Test
    @DisplayName("Redacts API keys preserving prefix and masking secret")
    void redact_ApiKey_Masked() {
        String log = "Request failed with key: slb_live_01c1646abcdef01234567890abcdef";
        String redacted = LogRedactionHelper.redact(log);
        assertThat(redacted).doesNotContain("abcdef01234567890abcdef");
        assertThat(redacted).contains("slb_live_01c1********");
    }

    @Test
    @DisplayName("Redacts Webhook signing secrets")
    void redact_WebhookSecret_Masked() {
        String log = "Webhook dispatch signed using whsec_abcdef1234567890abcdef1234567890";
        String redacted = LogRedactionHelper.redact(log);
        assertThat(redacted).doesNotContain("abcdef1234567890abcdef1234567890");
        assertThat(redacted).contains("whsec_********");
    }

    @Test
    @DisplayName("Redacts JWT tokens")
    void redact_JwtToken_Masked() {
        String jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dozG4m1st9J_test";
        String log = "Authorization: Bearer " + jwt;
        String redacted = LogRedactionHelper.redact(log);
        assertThat(redacted).doesNotContain(jwt);
        assertThat(redacted).contains("[REDACTED_TOKEN]");
    }

    @Test
    @DisplayName("Redacts password fields in JSON payloads")
    void redact_PasswordInJson_Masked() {
        String json = "{\"username\": \"admin\", \"password\": \"SuperSecretP@ss123\"}";
        String redacted = LogRedactionHelper.redact(json);
        assertThat(redacted).doesNotContain("SuperSecretP@ss123");
        assertThat(redacted).contains("\"password\": \"[REDACTED_PASSWORD]\"");
    }
}
