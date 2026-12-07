package com.smartlb.smartlb_ai.service.developer;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Set;

@Component
@Slf4j
public class WebhookSsrfValidator {

    private static final Set<String> ALLOWED_SCHEMES = Set.of("http", "https");

    @FunctionalInterface
    public interface DnsResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private final DnsResolver dnsResolver;

    public WebhookSsrfValidator() {
        this(InetAddress::getAllByName);
    }

    public WebhookSsrfValidator(DnsResolver dnsResolver) {
        this.dnsResolver = dnsResolver != null ? dnsResolver : InetAddress::getAllByName;
    }

    /**
     * Validate that a target webhook URL is safe from Server-Side Request Forgery (SSRF).
     *
     * @param targetUrl the URL to inspect
     * @throws IllegalArgumentException if the URL is invalid or resolves to a private/internal network
     */
    public void validateUrl(String targetUrl) {
        if (targetUrl == null || targetUrl.isBlank()) {
            throw new IllegalArgumentException("Webhook URL cannot be empty");
        }

        URI uri;
        try {
            uri = URI.create(targetUrl.trim());
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid webhook URL syntax: " + targetUrl);
        }

        String scheme = uri.getScheme();
        if (scheme == null || !ALLOWED_SCHEMES.contains(scheme.toLowerCase())) {
            throw new IllegalArgumentException("Webhook URL scheme must be HTTP or HTTPS: " + targetUrl);
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("Webhook URL must contain a valid host: " + targetUrl);
        }

        // Check common local names directly
        String lowerHost = host.toLowerCase().trim();
        if (lowerHost.equals("localhost") || lowerHost.endsWith(".localhost") || lowerHost.endsWith(".local") || lowerHost.endsWith(".internal")) {
            throw new IllegalArgumentException("SSRF Protection: Destination host is restricted: " + host);
        }

        // Resolve DNS and check all resolved IP addresses
        try {
            InetAddress[] addresses = dnsResolver.resolve(host);
            for (InetAddress addr : addresses) {
                if (isRestrictedAddress(addr)) {
                    log.warn("Blocked SSRF webhook attempt to host {} resolving to restricted IP {}", host, addr.getHostAddress());
                    throw new IllegalArgumentException(
                        "SSRF Protection: Destination resolves to a restricted IP address: " + addr.getHostAddress()
                    );
                }
            }
        } catch (UnknownHostException e) {
            log.warn("DNS resolution failed for webhook host: {}", host);
            throw new IllegalArgumentException("Webhook destination host could not be resolved: " + host);
        }
    }

    /**
     * Checks if an IP address falls into loopback, private RFC 1918, link-local, or cloud metadata.
     */
    public boolean isRestrictedAddress(InetAddress addr) {
        if (addr.isAnyLocalAddress() || addr.isLoopbackAddress() || addr.isLinkLocalAddress() || addr.isSiteLocalAddress() || addr.isMulticastAddress()) {
            return true;
        }

        byte[] bytes = addr.getAddress();
        if (bytes.length == 4) {
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;

            // 127.0.0.0/8 (Loopback)
            if (b0 == 127) return true;

            // 10.0.0.0/8 (Private)
            if (b0 == 10) return true;

            // 172.16.0.0/12 (Private)
            if (b0 == 172 && (b1 >= 16 && b1 <= 31)) return true;

            // 192.168.0.0/16 (Private)
            if (b0 == 192 && b1 == 168) return true;

            // 169.254.0.0/16 (Link Local & AWS/GCP/Azure Cloud Metadata 169.254.169.254)
            if (b0 == 169 && b1 == 254) return true;

            // 0.0.0.0/8 (Broadcast/This Host)
            if (b0 == 0) return true;
        }

        return false;
    }
}
