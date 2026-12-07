package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TargetSecurityValidator SSRF Hardening Unit Tests")
class TargetSecurityValidatorTest {

    private TargetSecurityValidator validator;
    private SmartLbProperties properties;

    @BeforeEach
    void setUp() {
        properties = new SmartLbProperties();
        validator = new TargetSecurityValidator(properties);
    }

    @ParameterizedTest(name = "Metadata host blocked: {0}")
    @ValueSource(strings = {
        "169.254.169.254",
        "169.254.170.2",
        "metadata.google.internal",
        "instance-data",
        "100.100.100.200",
        "fd00:ec2::254",
        "metadata.azure.com"
    })
    @DisplayName("Blocks known cloud metadata endpoints unconditionally even if allowPrivate=true")
    void testBlocksCloudMetadataEndpoints(String host) {
        assertThat(validator.isTargetAllowed(host, 80, true)).isFalse();
        assertThat(validator.isTargetAllowed(host, 80, false)).isFalse();
    }

    @ParameterizedTest(name = "Encoded metadata bypass blocked: {0}")
    @ValueSource(strings = {
        "2852039166",               // Decimal DWORD for 169.254.169.254
        "0xa9.0xfe.0xa9.0xfe",       // Hex dotted for 169.254.169.254
        "0251.0376.0251.0376",       // Octal dotted for 169.254.169.254
        "[::ffff:169.254.169.254]",  // IPv6 mapped IPv4 metadata
        "::ffff:169.254.169.254"
    })
    @DisplayName("Blocks decimal, hex, octal, and IPv6-mapped metadata bypass variants")
    void testBlocksMetadataBypassVariants(String host) {
        assertThat(validator.isTargetAllowed(host, 80, true)).isFalse();
        assertThat(validator.isTargetAllowed(host, 80, false)).isFalse();
    }

    @ParameterizedTest(name = "Private IP blocked when allowPrivate=false: {0}")
    @ValueSource(strings = {
        "127.0.0.1",
        "localhost",
        "2130706433",               // Decimal DWORD for 127.0.0.1
        "0177.0.0.1",               // Octal for 127.0.0.1
        "[::1]",                    // IPv6 loopback
        "::1",
        "10.0.0.1",                 // RFC 1918 Class A
        "172.16.0.1",               // RFC 1918 Class B
        "192.168.1.1",              // RFC 1918 Class C
        "100.64.0.1",               // Carrier Grade NAT
        "0.0.0.0"                   // Any local
    })
    @DisplayName("Blocks loopback and private subnets when allowPrivate=false")
    void testBlocksPrivateSubnetsWhenDisallowed(String host) {
        assertThat(validator.isTargetAllowed(host, 8080, false)).isFalse();
    }

    @Test
    @DisplayName("Allows private targets in local development mode when allowPrivate=true")
    void testAllowsPrivateTargetsInDevMode() {
        assertThat(validator.isTargetAllowed("127.0.0.1", 8080, true)).isTrue();
        assertThat(validator.isTargetAllowed("10.0.1.5", 8080, true)).isTrue();
    }

    @Test
    @DisplayName("Rejects invalid port ranges")
    void testRejectsInvalidPorts() {
        assertThat(validator.isTargetAllowed("8.8.8.8", 0, false)).isFalse();
        assertThat(validator.isTargetAllowed("8.8.8.8", -1, false)).isFalse();
        assertThat(validator.isTargetAllowed("8.8.8.8", 65536, false)).isFalse();
    }

    @Test
    @DisplayName("Rejects null or blank host")
    void testRejectsNullOrBlankHost() {
        assertThat(validator.isTargetAllowed(null, 80, false)).isFalse();
        assertThat(validator.isTargetAllowed("", 80, false)).isFalse();
        assertThat(validator.isTargetAllowed("   ", 80, false)).isFalse();
    }

    @Test
    @DisplayName("Allows legitimate public IP addresses")
    void testAllowsLegitimatePublicIps() {
        assertThat(validator.isTargetAllowed("8.8.8.8", 443, false)).isTrue();
        assertThat(validator.isTargetAllowed("1.1.1.1", 80, false)).isTrue();
    }
}
