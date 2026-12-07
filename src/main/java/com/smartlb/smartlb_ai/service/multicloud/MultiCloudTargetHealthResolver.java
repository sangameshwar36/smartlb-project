package com.smartlb.smartlb_ai.service.multicloud;

import com.smartlb.smartlb_ai.dto.multicloud.CloudTargetHealthCheckResult;
import com.smartlb.smartlb_ai.enums.CloudProvider;
import com.smartlb.smartlb_ai.service.TargetSecurityValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Locale;

/**
 * MultiCloudTargetHealthResolver normalizes target health and security checks across
 * AWS, GCP, Azure, and Hybrid On-Premises infrastructures, strictly enforcing SSRF defenses
 * against AWS metadata, GCP metadata, and Azure IMDS endpoints.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MultiCloudTargetHealthResolver {

    private final TargetSecurityValidator securityValidator;

    /**
     * Resolves and validates a multi-cloud backend target for safe health probing.
     *
     * @param host Target host or IP
     * @param port Target TCP port
     * @param provider Inferred or configured CloudProvider
     * @return CloudTargetHealthCheckResult with validation and security findings
     */
    public CloudTargetHealthCheckResult evaluateTarget(String host, int port, CloudProvider provider) {
        if (host == null || host.isBlank() || port < 1 || port > 65535) {
            return new CloudTargetHealthCheckResult(
                host, port, provider, false, false, "Invalid host or port range (1-65535)"
            );
        }

        String normalizedHost = host.trim().toLowerCase(Locale.ROOT);
        boolean isMetadata = isKnownCloudMetadataEndpoint(normalizedHost);

        if (isMetadata) {
            log.warn("MultiCloudTargetHealthResolver: Blocked attempt to probe {} cloud metadata endpoint: {}:{}",
                provider, host, port);
            return new CloudTargetHealthCheckResult(
                host, port, provider, false, true,
                "Access to " + (provider != null ? provider : "cloud") + " instance metadata service (IMDS) is strictly prohibited"
            );
        }

        boolean allowed = securityValidator.isTargetAllowed(host, port, false);
        if (!allowed) {
            return new CloudTargetHealthCheckResult(
                host, port, provider, false, false,
                "Target fails SSRF security policy (private subnet, loopback, or blocked destination)"
            );
        }

        return new CloudTargetHealthCheckResult(
            host, port, provider, true, false,
            "Target validated and safe for health probing across " + (provider != null ? provider.name() : "multi-cloud")
        );
    }

    /**
     * Specific cloud metadata endpoint check covering AWS, GCP, and Azure IMDS.
     */
    public boolean isKnownCloudMetadataEndpoint(String host) {
        if (host == null) {
            return false;
        }
        String clean = host.trim().toLowerCase(Locale.ROOT);
        if (clean.startsWith("[") && clean.endsWith("]")) {
            clean = clean.substring(1, clean.length() - 1);
        }
        return clean.equals("169.254.169.254") ||
               clean.equals("169.254.170.2") ||
               clean.equals("metadata.google.internal") ||
               clean.equals("metadata.google") ||
               clean.equals("metadata.azure.com") ||
               clean.equals("168.63.129.16") || // Azure WireServer / IMDS
               clean.equals("100.100.100.200") || // Alibaba metadata
               clean.equals("fd00:ec2::254"); // AWS IPv6 metadata
    }
}
