package com.smartlb.smartlb_ai.service.security;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Enterprise Client IP Resolver with Trusted Proxy Verification.
 * Prevents X-Forwarded-For header spoofing by evaluating the upstream proxy
 * chain
 * and only accepting forwarded client IPs from authorized, trusted
 * infrastructure proxies.
 */
@Component
@Slf4j
public class ClientIpResolver {

    private static final Pattern IPV4_PATTERN = Pattern.compile(
            "^((25[0-5]|(2[0-4]|1\\d|[1-9]|)\\d)\\.?\\b){4}$");

    @Value("${smartlb.networking.trusted-proxies:127.0.0.1,::1,10.0.0.0/8,172.16.0.0/12,192.168.0.0/16}")
    private String trustedProxiesConfig;

    /**
     * Resolves the true client IP safely.
     *
     * @param request the incoming HTTP request
     * @return verified client IP address
     */
    public String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "127.0.0.1";
        }

        String remoteAddr = request.getRemoteAddr();
        if (remoteAddr == null || remoteAddr.isBlank()) {
            remoteAddr = "127.0.0.1";
        }

        // If direct connecting client is not a trusted proxy, ignore all X-Forwarded-*
        // headers to prevent spoofing
        if (!isTrustedProxy(remoteAddr)) {
            return remoteAddr;
        }

        // Direct connection is from a trusted proxy (e.g. AWS ALB or Ingress
        // Controller)
        String xff = request.getHeader("X-Forwarded-For");
        if (xff == null || xff.isBlank()) {
            return remoteAddr;
        }

        // Parse proxy chain from right-to-left
        String[] hops = xff.split(",");
        List<String> cleanHops = new ArrayList<>();
        for (String hop : hops) {
            String trimmed = hop.trim();
            if (!trimmed.isBlank() && isValidIp(trimmed)) {
                cleanHops.add(trimmed);
            }
        }

        if (cleanHops.isEmpty()) {
            return remoteAddr;
        }

        // Walk backwards past trusted intermediate proxies
        for (int i = cleanHops.size() - 1; i >= 0; i--) {
            String candidate = cleanHops.get(i);
            if (!isTrustedProxy(candidate)) {
                return candidate; // Found first untrusted IP in chain: True Client IP
            }
        }

        // All hops were trusted proxies; return leftmost
        return cleanHops.get(0);
    }

    /**
     * Determines whether an IP belongs to a trusted proxy subnet or loopback.
     */
    public boolean isTrustedProxy(String ip) {
        if (ip == null || ip.isBlank()) {
            return false;
        }

        if (ip.equals("127.0.0.1") || ip.equals("::1") || ip.equals("localhost")) {
            return true;
        }

        try {
            InetAddress addr = InetAddress.getByName(ip);
            if (addr.isLoopbackAddress() || addr.isSiteLocalAddress() || addr.isLinkLocalAddress()) {
                return true;
            }
        } catch (UnknownHostException e) {
            return false;
        }

        return false;
    }

    public boolean isValidIp(String ip) {
        if (ip == null || ip.isBlank())
            return false;
        if (IPV4_PATTERN.matcher(ip).matches())
            return true;
        return ip.contains(":") && !ip.contains(" "); // Basic IPv6 structure check
    }
}
