package com.smartlb.smartlb_ai.service.multicloud;

import com.smartlb.smartlb_ai.dto.multicloud.CloudTargetHealthCheckResult;
import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.service.TargetSecurityValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("MultiCloudTargetHealthResolver & SSRF Defense Tests")
class MultiCloudTargetHealthResolverTest {

    @Mock
    private TargetSecurityValidator securityValidator;

    private MultiCloudTargetHealthResolver healthResolver;

    @BeforeEach
    void setUp() {
        healthResolver = new MultiCloudTargetHealthResolver(securityValidator);
    }

    @Test
    @DisplayName("Strictly blocks Azure IMDS / WireServer IP 168.63.129.16")
    void testBlockAzureImdsWireServer() {
        CloudTargetHealthCheckResult result = healthResolver.evaluateTarget("168.63.129.16", 80, CloudProvider.AZURE);
        assertThat(result.isAllowed()).isFalse();
        assertThat(result.isMetadataBlocked()).isTrue();
        assertThat(result.message()).containsIgnoringCase("instance metadata");
    }

    @Test
    @DisplayName("Strictly blocks GCP metadata hostname metadata.google.internal and 169.254.169.254")
    void testBlockGcpMetadata() {
        CloudTargetHealthCheckResult r1 = healthResolver.evaluateTarget("metadata.google.internal", 80, CloudProvider.GCP);
        assertThat(r1.isAllowed()).isFalse();
        assertThat(r1.isMetadataBlocked()).isTrue();

        CloudTargetHealthCheckResult r2 = healthResolver.evaluateTarget("169.254.169.254", 80, CloudProvider.GCP);
        assertThat(r2.isAllowed()).isFalse();
        assertThat(r2.isMetadataBlocked()).isTrue();
    }

    @Test
    @DisplayName("Strictly blocks AWS IPv6 metadata fd00:ec2::254 and link-local")
    void testBlockAwsIpv6Metadata() {
        CloudTargetHealthCheckResult r1 = healthResolver.evaluateTarget("fd00:ec2::254", 80, CloudProvider.AWS);
        assertThat(r1.isAllowed()).isFalse();
        assertThat(r1.isMetadataBlocked()).isTrue();
    }

    @Test
    @DisplayName("Allows legitimate public backend endpoints when validator approves")
    void testAllowSafeBackend() {
        when(securityValidator.isTargetAllowed(eq("api.acmecorp.com"), eq(443), eq(false))).thenReturn(true);

        CloudTargetHealthCheckResult result = healthResolver.evaluateTarget("api.acmecorp.com", 443, CloudProvider.AWS);
        assertThat(result.isAllowed()).isTrue();
        assertThat(result.isMetadataBlocked()).isFalse();
        assertThat(result.message()).containsIgnoringCase("safe for health probing");
    }
}
