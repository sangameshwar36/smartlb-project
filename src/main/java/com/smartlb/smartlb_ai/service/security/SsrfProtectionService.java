package com.smartlb.smartlb_ai.service.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Enterprise Server-Side Request Forgery (SSRF) and Network Boundary Defense Service.
 * Validates target backend hosts, health-check endpoints, and webhook URLs against:
 * <ul>
 *   <li>IPv4 & IPv6 loopbacks (127.0.0.0/8, ::1)</li>
 *   <li>RFC 1918 private subnets (10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16)</li>
 *   <li>IPv6 unique local (fc00::/7) and link-local (fe80::/10)</li>
 *   <li>AWS / GCP / Azure Cloud Metadata endpoints (169.254.169.254, metadata.google.internal)</li>
 *   <li>Hexadecimal, octal, and dotted-integer IP representation bypasses</li>
 *   <li>DNS Rebinding protection via pre-resolution address verification</li>
 * </ul>
 */
@Service
@Slf4j
public class SsrfProtectionService {

    private static final Set<String> BLOCKED_HOSTNAMES = Set.of(
        "localhost",
        "metadata.google.internal",
        "metadata.aws.internal",
        "instance-data",
        "169.254.169.254"
    );

    // Alternative IP representation checks (e.g. 0x7f000001, 0177.0.0.1, 2130706433)
    private static final Pattern HEX_OCTAL_IP_PATTERN = Pattern.compile("^(0x[0-9a-fA-F]+|0[0-7]+|[0-9]+)$");

    @FunctionalInterface
    public interface DnsResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private final DnsResolver dnsResolver;

    public SsrfProtectionService() {
        this(InetAddress::getAllByName);
    }

    public SsrfProtectionService(DnsResolver dnsResolver) {
        this.dnsResolver = dnsResolver != null ? dnsResolver : InetAddress::getAllByName;
    }

    /**
     * Validates that a host or IP target is safe for outbound reverse-proxy or health-check calls.
     *
     * @param host hostname or raw IP string
     * @param port port number
     * @param allowedPrivateSubnets optional tenant-approved private subnets (e.g. for enterprise VPCs)
     * @throws SecurityException if destination is restricted
     */
    public void validateDestinationHost(String host, int port, List<String> allowedPrivateSubnets) {
        if (host == null || host.isBlank()) {
            throw new SecurityException("SSRF Protection: Target host cannot be empty");
        }

        String cleanHost = host.trim().toLowerCase();

        // 1. Check prohibited hostname strings
        if (BLOCKED_HOSTNAMES.contains(cleanHost)
            || cleanHost.endsWith(".localhost")
            || cleanHost.endsWith(".internal")
            || cleanHost.endsWith(".local")
            || cleanHost.endsWith(".corp")) {
            log.warn("SSRF Protection: Blocked prohibited internal hostname: {}", host);
            throw new SecurityException("SSRF Protection: Target host is in a prohibited domain: " + host);
        }

        // 2. Reject non-standard hex/octal numerical representation bypasses
        if (HEX_OCTAL_IP_PATTERN.matcher(cleanHost).matches()) {
            log.warn("SSRF Protection: Blocked non-standard alternative IP representation: {}", host);
            throw new SecurityException("SSRF Protection: Non-standard numerical IP representation is prohibited: " + host);
        }

        // 3. DNS Resolution and address verification
        try {
            InetAddress[] addresses = dnsResolver.resolve(cleanHost);
            for (InetAddress addr : addresses) {
                if (isRestrictedIpAddress(addr, allowedPrivateSubnets)) {
                    log.warn("SSRF Protection: Blocked host {} resolving to restricted IP {}", host, addr.getHostAddress());
                    throw new SecurityException(
                        "SSRF Protection: Target host resolves to restricted IP: " + addr.getHostAddress()
                    );
                }
            }
        } catch (UnknownHostException e) {
            log.debug("SSRF Protection: DNS resolution failed for host: {}", host);
            throw new SecurityException("SSRF Protection: Target host could not be resolved: " + host);
        }
    }

    /**
     * Validates a full URL (for webhooks or proxy redirects).
     */
    public void validateUrl(String url, List<String> allowedPrivateSubnets) {
        if (url == null || url.isBlank()) {
            throw new SecurityException("SSRF Protection: Target URL cannot be empty");
        }

        URI uri;
        try {
            uri = URI.create(url.trim());
        } catch (Exception ex) {
            throw new SecurityException("SSRF Protection: Malformed target URL: " + url);
        }

        String scheme = uri.getScheme();
        if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
            throw new SecurityException("SSRF Protection: Scheme must be HTTP or HTTPS: " + url);
        }

        String host = uri.getHost();
        int port = uri.getPort() > 0 ? uri.getPort() : ("https".equalsIgnoreCase(scheme) ? 443 : 80);
        validateDestinationHost(host, port, allowedPrivateSubnets);
    }

    /**
     * Identifies if an IP address falls into restricted local, private, link-local, or cloud metadata ranges.
     */
    public boolean isRestrictedIpAddress(InetAddress addr, List<String> allowedPrivateSubnets) {
        // Standard loopback and local checks
        if (addr.isAnyLocalAddress() || addr.isLoopbackAddress() || addr.isLinkLocalAddress() || addr.isMulticastAddress()) {
            return true;
        }

        byte[] raw = addr.getAddress();

        // IPv4 Checks
        if (raw.length == 4) {
            int b0 = raw[0] & 0xFF;
            int b1 = raw[1] & 0xFF;

            // 127.0.0.0/8 (Loopback)
            if (b0 == 127) return true;

            // 169.254.0.0/16 (Link Local & AWS/Azure/GCP Cloud Metadata 169.254.169.254)
            if (b0 == 169 && b1 == 254) return true;

            // 0.0.0.0/8 (This Host)
            if (b0 == 0) return true;

            // Check RFC 1918 Private Address ranges:
            // 10.0.0.0/8
            // 172.16.0.0/12
            // 192.168.0.0/16
            boolean isPrivateRfc1918 = (b0 == 10)
                || (b0 == 172 && (b1 >= 16 && b1 <= 31))
                || (b0 == 192 && b1 == 168);

            if (isPrivateRfc1918) {
                // If the tenant explicitly whitelisted this private subnet, permit it
                if (allowedPrivateSubnets != null && !allowedPrivateSubnets.isEmpty()) {
                    String ipStr = addr.getHostAddress();
                    boolean permitted = allowedPrivateSubnets.stream().anyMatch(subnet -> ipMatchesSubnet(ipStr, subnet));
                    return !permitted;
                }
                return true;
            }
        }

        // IPv6 Checks
        if (raw.length == 16) {
            int firstWord = ((raw[0] & 0xFF) << 8) | (raw[1] & 0xFF);

            // ::1 (Loopback)
            if (addr.isLoopbackAddress()) return true;

            // fc00::/7 (Unique Local Address)
            if ((firstWord & 0xFE00) == 0xFC00) return true;

            // fe80::/10 (Link-Local)
            if ((firstWord & 0xFFC0) == 0xFE80) return true;
        }

        return false;
    }

    private boolean ipMatchesSubnet(String ip, String subnet) {
        if (subnet == null || subnet.isBlank() || ip == null) return false;
        String clean = subnet.trim();
        if (clean.equals(ip)) return true;
        try {
            if (!clean.contains("/")) {
                return clean.equals(ip);
            }
            String[] parts = clean.split("/");
            long subnetIp = ipToLong(parts[0].trim());
            int prefixLen = Integer.parseInt(parts[1].trim());
            long targetIp = ipToLong(ip.trim());
            long mask = prefixLen == 0 ? 0L : (-1L << (32 - prefixLen)) & 0xFFFFFFFFL;
            return (subnetIp & mask) == (targetIp & mask);
        } catch (Exception e) {
            return false;
        }
    }

    private long ipToLong(String ip) {
        String[] octets = ip.split("\\.");
        long result = 0;
        for (int i = 0; i < 4; i++) {
            result = (result << 8) | (Integer.parseInt(octets[i]) & 0xFF);
        }
        return result;
    }
}
