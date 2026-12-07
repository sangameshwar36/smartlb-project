package com.smartlb.smartlb_ai.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("JWT Key Rotation and Dual-Key Validation Unit Tests")
class JwtKeyRotationAndSecurityValidationTest {

    // Primary key: "test-primary-secret-key-32bytes-base64-a" -> base64
    private static final String PRIMARY_SECRET = "dGVzdC1wcmltYXJ5LXNlY3JldC1rZXktMzJieXRlcy1iYXNlNjQtYQ==";
    // Secondary/previous key: "test-previous-secret-key-32bytes-base64-b" -> base64
    private static final String PREVIOUS_SECRET = "dGVzdC1wcmV2aW91cy1zZWNyZXQta2V5LTMyYnl0ZXMtYmFzZTY0LWI=";
    // Unrelated 32-byte key
    private static final String UNRELATED_SECRET = "dW5yZWxhdGVkLXNlY3JldC1rZXktMzJieXRlcy1iYXNlNjQtYw==";

    @Test
    @DisplayName("Dual-key provider validates tokens signed with primary key")
    void testValidateTokenSignedWithPrimaryKey() {
        JwtTokenProvider provider = new JwtTokenProvider();
        ReflectionTestUtils.setField(provider, "jwtSecret", PRIMARY_SECRET);
        ReflectionTestUtils.setField(provider, "previousSecret", PREVIOUS_SECRET);
        ReflectionTestUtils.setField(provider, "jwtExpirationMs", 3600000L);
        provider.init();

        String token = provider.generateToken("user@example.com");

        assertThat(provider.validateToken(token)).isTrue();
        assertThat(provider.getEmailFromToken(token)).isEqualTo("user@example.com");
    }

    @Test
    @DisplayName("Dual-key provider validates legacy tokens signed with previous key during key rollover")
    void testValidateTokenSignedWithPreviousKeyDuringRotation() {
        // 1. Generate token using old/previous secret
        JwtTokenProvider oldProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(oldProvider, "jwtSecret", PREVIOUS_SECRET);
        ReflectionTestUtils.setField(oldProvider, "jwtExpirationMs", 3600000L);
        oldProvider.init();

        String legacyToken = oldProvider.generateToken("legacy-user@example.com");

        // 2. New provider has rotated primary key, with old key in previousSecret
        JwtTokenProvider rotatedProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(rotatedProvider, "jwtSecret", PRIMARY_SECRET);
        ReflectionTestUtils.setField(rotatedProvider, "previousSecret", PREVIOUS_SECRET);
        ReflectionTestUtils.setField(rotatedProvider, "jwtExpirationMs", 3600000L);
        rotatedProvider.init();

        // 3. New provider must accept the legacy token transparently
        assertThat(rotatedProvider.validateToken(legacyToken)).isTrue();
        assertThat(rotatedProvider.getEmailFromToken(legacyToken)).isEqualTo("legacy-user@example.com");
    }

    @Test
    @DisplayName("Provider without previousSecret rejects tokens signed with old key")
    void testRejectsTokenWhenPreviousSecretNotConfigured() {
        JwtTokenProvider oldProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(oldProvider, "jwtSecret", PREVIOUS_SECRET);
        ReflectionTestUtils.setField(oldProvider, "jwtExpirationMs", 3600000L);
        oldProvider.init();

        String legacyToken = oldProvider.generateToken("legacy-user@example.com");

        // New provider only has primary key configured
        JwtTokenProvider newProviderOnly = new JwtTokenProvider();
        ReflectionTestUtils.setField(newProviderOnly, "jwtSecret", PRIMARY_SECRET);
        ReflectionTestUtils.setField(newProviderOnly, "jwtExpirationMs", 3600000L);
        newProviderOnly.init();

        assertThat(newProviderOnly.validateToken(legacyToken)).isFalse();
    }

    @Test
    @DisplayName("Dual-key provider rejects tokens signed with an unknown third secret")
    void testRejectsTokenFromUnknownThirdSecret() {
        JwtTokenProvider unknownProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(unknownProvider, "jwtSecret", UNRELATED_SECRET);
        ReflectionTestUtils.setField(unknownProvider, "jwtExpirationMs", 3600000L);
        unknownProvider.init();

        String invalidToken = unknownProvider.generateToken("hacker@example.com");

        JwtTokenProvider rotatedProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(rotatedProvider, "jwtSecret", PRIMARY_SECRET);
        ReflectionTestUtils.setField(rotatedProvider, "previousSecret", PREVIOUS_SECRET);
        ReflectionTestUtils.setField(rotatedProvider, "jwtExpirationMs", 3600000L);
        rotatedProvider.init();

        assertThat(rotatedProvider.validateToken(invalidToken)).isFalse();
    }

    @Test
    @DisplayName("Provider fails to initialize if previousSecret is present but malformed")
    void testFailsInitWhenPreviousSecretInvalid() {
        JwtTokenProvider provider = new JwtTokenProvider();
        ReflectionTestUtils.setField(provider, "jwtSecret", PRIMARY_SECRET);
        ReflectionTestUtils.setField(provider, "previousSecret", "too-short");
        ReflectionTestUtils.setField(provider, "jwtExpirationMs", 3600000L);

        assertThatThrownBy(provider::init)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("app.jwt.previous-secret");
    }
}
