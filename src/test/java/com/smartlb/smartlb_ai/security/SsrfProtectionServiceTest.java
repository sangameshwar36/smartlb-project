package com.smartlb.smartlb_ai.security;

import com.smartlb.smartlb_ai.service.security.SsrfProtectionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("SSRF and Network Boundary Protection Tests")
class SsrfProtectionServiceTest {

    private SsrfProtectionService ssrfService;

    @BeforeEach
    void setUp() {
        // Mock resolver returning fixed IPs for known test hostnames
        SsrfProtectionService.DnsResolver mockResolver = host -> {
            return switch (host) {
                case "public-api.example.com" -> new InetAddress[]{InetAddress.getByName("93.184.216.34")};
                case "local-loop.test" -> new InetAddress[]{InetAddress.getByName("127.0.0.1")};
                case "private-rfc1918.test" -> new InetAddress[]{InetAddress.getByName("10.20.30.40")};
                case "cloud-meta.test" -> new InetAddress[]{InetAddress.getByName("169.254.169.254")};
                case "vpc-backend.internal.net" -> new InetAddress[]{InetAddress.getByName("172.20.1.50")};
                default -> new InetAddress[]{InetAddress.getByName(host)};
            };
        };
        ssrfService = new SsrfProtectionService(mockResolver);
    }

    @Test
    @DisplayName("Should permit valid public internet addresses")
    void testPermitPublicHost() {
        assertThatCode(() -> ssrfService.validateDestinationHost("public-api.example.com", 443, Collections.emptyList()))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Should block loopback addresses")
    void testBlockLoopback() {
        assertThatThrownBy(() -> ssrfService.validateDestinationHost("localhost", 8080, Collections.emptyList()))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("prohibited domain");

        assertThatThrownBy(() -> ssrfService.validateDestinationHost("127.0.0.1", 8080, Collections.emptyList()))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("restricted IP");

        assertThatThrownBy(() -> ssrfService.validateDestinationHost("local-loop.test", 80, Collections.emptyList()))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("resolves to restricted IP: 127.0.0.1");
    }

    @Test
    @DisplayName("Should block RFC 1918 private IP addresses by default")
    void testBlockPrivateSubnetsByDefault() {
        assertThatThrownBy(() -> ssrfService.validateDestinationHost("10.0.0.1", 80, Collections.emptyList()))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("restricted IP");

        assertThatThrownBy(() -> ssrfService.validateDestinationHost("192.168.1.1", 80, Collections.emptyList()))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("restricted IP");
    }

    @Test
    @DisplayName("Should permit RFC 1918 private IP if explicitly whitelisted in tenant VPC subnets")
    void testPermitWhitelistedVpcSubnet() {
        List<String> allowedSubnets = List.of("172.20.0.0/16");
        assertThatCode(() -> ssrfService.validateDestinationHost("vpc-backend.internal.net", 8080, allowedSubnets))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Should block cloud metadata addresses (169.254.169.254)")
    void testBlockCloudMetadata() {
        assertThatThrownBy(() -> ssrfService.validateDestinationHost("169.254.169.254", 80, Collections.emptyList()))
                .isInstanceOf(SecurityException.class);

        assertThatThrownBy(() -> ssrfService.validateDestinationHost("metadata.google.internal", 80, Collections.emptyList()))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("prohibited domain");
    }

    @Test
    @DisplayName("Should block alternative hex/octal numerical IP bypasses")
    void testBlockHexOctalBypass() {
        assertThatThrownBy(() -> ssrfService.validateDestinationHost("0x7f000001", 80, Collections.emptyList()))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("Non-standard numerical IP representation");
    }

    @Test
    @DisplayName("Should validate and reject malicious URLs with non-http/https schemes")
    void testRejectNonHttpSchemes() {
        assertThatThrownBy(() -> ssrfService.validateUrl("file:///etc/passwd", Collections.emptyList()))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("Scheme must be HTTP or HTTPS");

        assertThatThrownBy(() -> ssrfService.validateUrl("gopher://127.0.0.1:70", Collections.emptyList()))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("Scheme must be HTTP or HTTPS");
    }
}

