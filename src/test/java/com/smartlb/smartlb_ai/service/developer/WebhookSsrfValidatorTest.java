package com.smartlb.smartlb_ai.service.developer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("WebhookSsrfValidator Unit Tests")
class WebhookSsrfValidatorTest {

    // Test validator with deterministic offline resolver for mock hosts
    private final WebhookSsrfValidator validator = new WebhookSsrfValidator(host -> {
        if ("example.com".equals(host)) {
            return new InetAddress[]{ InetAddress.getByName("93.184.216.34") };
        }
        return InetAddress.getAllByName(host);
    });

    @Test
    @DisplayName("Allows valid public HTTP/HTTPS destinations")
    void validateUrl_ValidPublicUrl_Success() {
        assertThatCode(() -> validator.validateUrl("https://example.com/webhook"))
            .doesNotThrowAnyException();

        assertThatCode(() -> validator.validateUrl("https://93.184.216.34/webhook"))
            .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Blocks localhost and loopback IP addresses")
    void validateUrl_Loopback_ThrowsException() {
        assertThatThrownBy(() -> validator.validateUrl("http://localhost:8080/hook"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("SSRF Protection");

        assertThatThrownBy(() -> validator.validateUrl("http://127.0.0.1:8080/hook"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("SSRF Protection");
    }

    @Test
    @DisplayName("Blocks private RFC 1918 subnets (10.x, 192.168.x, 172.16.x)")
    void validateUrl_PrivateSubnets_ThrowsException() {
        assertThatThrownBy(() -> validator.validateUrl("http://10.0.0.1/hook"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("SSRF Protection");

        assertThatThrownBy(() -> validator.validateUrl("http://192.168.1.20/hook"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("SSRF Protection");

        assertThatThrownBy(() -> validator.validateUrl("http://172.16.0.5/hook"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("SSRF Protection");
    }

    @Test
    @DisplayName("Blocks link-local and cloud metadata IP (169.254.169.254)")
    void validateUrl_CloudMetadata_ThrowsException() {
        assertThatThrownBy(() -> validator.validateUrl("http://169.254.169.254/latest/meta-data"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("SSRF Protection");
    }

    @Test
    @DisplayName("Blocks non-HTTP schemes")
    void validateUrl_InvalidScheme_ThrowsException() {
        assertThatThrownBy(() -> validator.validateUrl("ftp://example.com/hook"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("scheme must be HTTP or HTTPS");

        assertThatThrownBy(() -> validator.validateUrl("file:///etc/passwd"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("scheme must be HTTP or HTTPS");
    }
}
