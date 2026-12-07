package com.smartlb.smartlb_ai.security;

import com.smartlb.smartlb_ai.service.security.TotpService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TOTP Multi-Factor Authentication Service Tests")
class TotpServiceTest {

    private TotpService totpService;

    @BeforeEach
    void setUp() {
        totpService = new TotpService();
    }

    @Test
    @DisplayName("Should generate valid Base32 secret and QR code URI")
    void testSecretAndQrCodeGeneration() {
        String secret = totpService.generateSecret();
        assertThat(secret).isNotBlank();

        String uri = totpService.getOtpAuthUri(secret, "user@example.com", "SmartLB-AI");
        assertThat(uri).startsWith("otpauth://totp/SmartLB-AI:user%40example.com?secret=" + secret);
        assertThat(uri).contains("algorithm=SHA1");
        assertThat(uri).contains("digits=6");
        assertThat(uri).contains("period=30");

        List<String> backupCodes = totpService.generateBackupCodes(8);
        assertThat(backupCodes).hasSize(8);
        assertThat(backupCodes.get(0)).matches("^[A-Z0-9]{4}-[A-Z0-9]{4}$");
    }

    @Test
    @DisplayName("Should verify valid generated TOTP code")
    void testVerifyValidTotp() throws Exception {
        String secret = totpService.generateSecret();
        byte[] keyBytes = TotpService.decodeBase32(secret);
        long currentStep = System.currentTimeMillis() / 1000L / 30L;
        String validCode = totpService.generateOtp(keyBytes, currentStep);

        boolean verified = totpService.verifyCode(secret, validCode, 1);
        assertThat(verified).isTrue();
    }

    @Test
    @DisplayName("Should reject invalid TOTP code")
    void testRejectInvalidTotp() throws Exception {
        String secret = totpService.generateSecret();
        byte[] keyBytes = TotpService.decodeBase32(secret);
        long currentStep = System.currentTimeMillis() / 1000L / 30L;
        String validCode = totpService.generateOtp(keyBytes, currentStep);

        // Derive an intentionally invalid code
        int num = Integer.parseInt(validCode);
        String invalidCode = String.format("%06d", (num + 123456) % 1000000);

        boolean verified = totpService.verifyCode(secret, invalidCode, 0);
        assertThat(verified).isFalse();
    }

    @Test
    @DisplayName("Should correctly encode and decode Base32")
    void testBase32Encoding() {
        byte[] original = "SmartLB-AI-Zero-Trust-2026".getBytes();
        String encoded = TotpService.encodeBase32(original);
        assertThat(encoded).isNotBlank();

        byte[] decoded = TotpService.decodeBase32(encoded);
        assertThat(new String(decoded)).isEqualTo("SmartLB-AI-Zero-Trust-2026");
    }
}
