package com.smartlb.smartlb_ai.service.developer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("WebhookSignatureService Unit Tests")
class WebhookSignatureServiceTest {

    private final WebhookSignatureService signatureService = new WebhookSignatureService();

    @Test
    @DisplayName("generateSignatureHeader creates valid t=...,v1=... format and verifySignature verifies it")
    void generateAndVerify_Success() {
        String payload = "{\"id\":\"evt_123\",\"type\":\"backend.failed\",\"tenantId\":1}";
        String secret = "whsec_test_secret_key_1234567890abcdef";

        String header = signatureService.generateSignatureHeader(payload, secret);

        assertThat(header).startsWith("t=");
        assertThat(header).contains(",v1=");

        boolean verified = signatureService.verifySignature(payload, header, secret, 300);
        assertThat(verified).isTrue();
    }

    @Test
    @DisplayName("verifySignature rejects tampered payload")
    void verifySignature_TamperedPayload_Rejected() {
        String originalPayload = "{\"event\":\"backend.failed\"}";
        String tamperedPayload = "{\"event\":\"backend.recovered\"}";
        String secret = "whsec_super_secret";

        String header = signatureService.generateSignatureHeader(originalPayload, secret);

        boolean verified = signatureService.verifySignature(tamperedPayload, header, secret, 300);
        assertThat(verified).isFalse();
    }

    @Test
    @DisplayName("verifySignature rejects wrong secret")
    void verifySignature_WrongSecret_Rejected() {
        String payload = "{\"event\":\"website.created\"}";
        String secret = "whsec_correct_secret";
        String wrongSecret = "whsec_wrong_secret";

        String header = signatureService.generateSignatureHeader(payload, secret);

        boolean verified = signatureService.verifySignature(payload, header, wrongSecret, 300);
        assertThat(verified).isFalse();
    }

    @Test
    @DisplayName("verifySignature rejects expired timestamp drift (> tolerance)")
    void verifySignature_ExpiredTimestamp_Rejected() {
        String payload = "{\"event\":\"scaling.started\"}";
        String secret = "whsec_secret";

        // Signature with timestamp 10 minutes ago
        long oldTimestamp = Instant.now().getEpochSecond() - 600;
        String sig = signatureService.computeHmacSha256(oldTimestamp + "." + payload, secret);
        String header = "t=" + oldTimestamp + ",v1=" + sig;

        boolean verified = signatureService.verifySignature(payload, header, secret, 300);
        assertThat(verified).isFalse();
    }
}

