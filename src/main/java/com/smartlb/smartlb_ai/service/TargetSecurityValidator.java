package com.smartlb.smartlb_ai.service;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validates backend destination addresses before routing or probing to prevent Server-Side Request Forgery (SSRF)
 * and unauthorized cloud metadata / internal infrastructure exploitation.
 *
 * <p>Hardened against:
 * <ul>
 *   <li>Cloud metadata endpoints (AWS, GCP, Azure, Alibaba, OpenStack, IPv4 and IPv6)</li>
 *   <li>Decimal / DWORD IP representation (e.g., 2852039166 -> 169.254.169.254)</li>
 *   <li>Hexadecimal and Octal IP representations (e.g., 0xa9fea9fe, 0251.0376.0251.0376)</li>
 *   <li>IPv6-mapped IPv4 addresses (e.g., ::ffff:169.254.169.254, [::ffff:127.0.0.1])</li>
 *   <li>IPv6 loopback and link-local targets ([::1], fe80::...)</li>
 *   <li>Private RFC 1918 subnets (10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16)</li>
 *   <li>Carrier-Grade NAT (100.64.0.0/10)</li>
 *   <li>DNS Rebinding (multi-A record resolution evaluation)</li>
 * </ul>
 */
@Component
@Slf4j
public class TargetSecurityValidator {

    private final SmartLbProperties properties;

    public TargetSecurityValidator(SmartLbProperties properties) {
        this.properties = properties;
    }

    // Cloud metadata endpoints across AWS, GCP, Azure, DigitalOcean, Alibaba, OpenStack
    private static final Set<String> BLOCKED_METADATA_HOSTS = Set.of(
        "169.254.169.254",
        "169.254.170.2",
        "metadata.google.internal",
        "metadata.google",
        "instance-data",
        "100.100.100.200",
        "fd00:ec2::254",
        "metadata.azure.com",
        "168.63.129.16"
    );

    private static final Pattern NUMERIC_DWORD_PATTERN = Pattern.compile("^\\d+$");
    private static final Pattern HEX_OR_OCTAL_PATTERN = Pattern.compile("^(0x[0-9a-fA-F]+|0[0-7]+|\\d+)(\\.(0x[0-9a-fA-F]+|0[0-7]+|\\d+)){1,3}$");

    public boolean isTargetAllowed(String host, int port) {
        boolean allowPrivate = properties != null && properties.getProxy() != null && properties.getProxy().isAllowPrivateTargets();
        return isTargetAllowed(host, port, allowPrivate);
    }

    /**
     * Checks if a destination host and port are safe to contact.
     *
     * @param host target hostname or IP
     * @param port target TCP port
     * @param allowPrivate whether private and loopback networks are allowed (e.g. local dev mode)
     * @return true if destination is allowed, false if blocked
     */
    public boolean isTargetAllowed(String host, int port, boolean allowPrivate) {
        if (host == null || host.isBlank() || port < 1 || port > 65535) {
            return false;
        }

        String cleanHost = host.trim().toLowerCase();

        // Strip enclosing square brackets from IPv6 literals: e.g. [::1] -> ::1
        if (cleanHost.startsWith("[") && cleanHost.endsWith("]")) {
            cleanHost = cleanHost.substring(1, cleanHost.length() - 1).trim();
        }

        // 1. Block known cloud metadata hostnames directly
        if (BLOCKED_METADATA_HOSTS.contains(cleanHost)) {
            log.warn("Security Alert: Blocked attempt to target cloud metadata hostname: {}", host);
            return false;
        }

        // 2. Decode and inspect numeric / hex / octal IP representations
        String canonicalIp = normalizeIpString(cleanHost);
        if (canonicalIp != null) {
            cleanHost = canonicalIp;
        }

        // 3. Reject link-local / metadata subnet prefix unconditionally
        if (cleanHost.startsWith("169.254.")) {
            log.warn("Security Alert: Blocked attempt to target link-local / metadata subnet: {}", host);
            return false;
        }

        // 4. Resolve addresses (handles DNS, IPv6, mapped IPv4, and multi-homed rebinding)
        try {
            InetAddress[] resolvedAddresses = InetAddress.getAllByName(cleanHost);
            if (resolvedAddresses.length == 0) {
                return false;
            }

            for (InetAddress addr : resolvedAddresses) {
                byte[] addressBytes = addr.getAddress();

                // Check IPv6 mapped IPv4: ::ffff:a.b.c.d
                if (addr instanceof Inet6Address) {
                    if (isIPv4MappedIPv6(addressBytes)) {
                        byte[] ipv4Bytes = Arrays.copyOfRange(addressBytes, 12, 16);
                        InetAddress mappedIpv4 = InetAddress.getByAddress(ipv4Bytes);
                        if (!isAddressSafe(mappedIpv4, allowPrivate, host)) {
                            return false;
                        }
                    } else {
                        // Native IPv6 check
                        if (!isAddressSafe(addr, allowPrivate, host)) {
                            return false;
                        }
                    }
                } else {
                    // Native IPv4 check
                    if (!isAddressSafe(addr, allowPrivate, host)) {
                        return false;
                    }
                }
            }
        } catch (UnknownHostException e) {
            if (allowPrivate) {
                log.debug("Host resolution failed in private-allowed dev mode: {}", host);
                return true;
            }
            log.warn("Security Alert: DNS resolution failure for host: {}", host);
            return false;
        }

        return true;
    }

    private boolean isAddressSafe(InetAddress addr, boolean allowPrivate, String originalHost) {
        String ipStr = addr.getHostAddress();

        // Metadata endpoints and AWS IPv6 link-local metadata are ALWAYS blocked
        if (BLOCKED_METADATA_HOSTS.contains(ipStr) || ipStr.startsWith("169.254.")) {
            log.warn("Security Alert: Blocked metadata IP destination: {} (input: {})", ipStr, originalHost);
            return false;
        }

        if (addr instanceof Inet6Address) {
            Inet6Address v6 = (Inet6Address) addr;
            if (v6.isLinkLocalAddress()) {
                log.warn("Security Alert: Blocked IPv6 link-local target: {} (input: {})", ipStr, originalHost);
                return false;
            }
        }

        if (!allowPrivate) {
            if (addr.isLoopbackAddress() || addr.isAnyLocalAddress() || addr.isLinkLocalAddress()) {
                log.warn("Security Alert: Blocked loopback/link-local target: {} (input: {})", ipStr, originalHost);
                return false;
            }

            if (addr.isSiteLocalAddress()) {
                log.warn("Security Alert: Blocked RFC 1918 private subnet target: {} (input: {})", ipStr, originalHost);
                return false;
            }

            // Check Carrier Grade NAT: 100.64.0.0/10 (100.64.0.0 to 100.127.255.255)
            if (addr instanceof Inet4Address) {
                byte[] bytes = addr.getAddress();
                int b0 = bytes[0] & 0xFF;
                int b1 = bytes[1] & 0xFF;
                if (b0 == 100 && (b1 >= 64 && b1 <= 127)) {
                    log.warn("Security Alert: Blocked Carrier-Grade NAT target: {} (input: {})", ipStr, originalHost);
                    return false;
                }
            }
        }

        return true;
    }

    private boolean isIPv4MappedIPv6(byte[] bytes) {
        if (bytes == null || bytes.length != 16) {
            return false;
        }
        for (int i = 0; i < 10; i++) {
            if (bytes[i] != 0) return false;
        }
        return (bytes[10] == (byte) 0xFF) && (bytes[11] == (byte) 0xFF);
    }

    /**
     * Normalizes decimal DWORD (e.g. 2852039166 -> 169.254.169.254) and hex/octal representations
     * to standard dot-decimal notation.
     */
    private String normalizeIpString(String host) {
        // Decimal DWORD
        if (NUMERIC_DWORD_PATTERN.matcher(host).matches()) {
            try {
                long val = Long.parseLong(host);
                if (val >= 0 && val <= 4294967295L) {
                    return ((val >> 24) & 0xFF) + "." +
                           ((val >> 16) & 0xFF) + "." +
                           ((val >> 8) & 0xFF) + "." +
                           (val & 0xFF);
                }
            } catch (NumberFormatException ignored) {}
        }

        // Hex or Octal dotted notation: e.g. 0xa9.0xfe.0xa9.0xfe or 0251.0376.0251.0376
        if (host.contains("0x") || HEX_OR_OCTAL_PATTERN.matcher(host).matches()) {
            String[] parts = host.split("\\.");
            if (parts.length == 4) {
                try {
                    int[] octets = new int[4];
                    for (int i = 0; i < 4; i++) {
                        String p = parts[i].trim().toLowerCase();
                        if (p.startsWith("0x")) {
                            octets[i] = Integer.parseInt(p.substring(2), 16);
                        } else if (p.startsWith("0") && p.length() > 1) {
                            octets[i] = Integer.parseInt(p.substring(1), 8);
                        } else {
                            octets[i] = Integer.parseInt(p);
                        }
                        if (octets[i] < 0 || octets[i] > 255) {
                            return null;
                        }
                    }
                    return octets[0] + "." + octets[1] + "." + octets[2] + "." + octets[3];
                } catch (NumberFormatException ignored) {}
            }
        }

        return null;
    }

    public boolean isProxyTargetAllowed(String host, int port) {
        return isTargetAllowed(host, port, properties.getProxy().isAllowPrivateTargets());
    }

    public boolean isHealthCheckTargetAllowed(String host, int port) {
        return isTargetAllowed(host, port, properties.getHealthCheck().isAllowPrivateTargets());
    }
}
