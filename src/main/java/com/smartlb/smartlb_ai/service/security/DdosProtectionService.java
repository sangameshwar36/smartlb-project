package com.smartlb.smartlb_ai.service.security;

import com.smartlb.smartlb_ai.dto.security.IpAccessRuleRequest;
import com.smartlb.smartlb_ai.entity.IpAccessRule;
import com.smartlb.smartlb_ai.enums.IpRuleAction;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.IpAccessRuleRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Layered DDoS and Traffic Abuse Protection Service.
 * Implements IP extraction, dynamic allow/denylists, per-IP token bucket rate limiting,
 * and automated progressive temporary ban for abusive flood sources.
 */
@Service
@Slf4j
public class DdosProtectionService {

    private final IpAccessRuleRepository ipRuleRepository;
    private final ClientIpResolver clientIpResolver;

    @org.springframework.beans.factory.annotation.Autowired
    public DdosProtectionService(IpAccessRuleRepository ipRuleRepository, ClientIpResolver clientIpResolver) {
        this.ipRuleRepository = ipRuleRepository;
        this.clientIpResolver = clientIpResolver != null ? clientIpResolver : new ClientIpResolver();
    }

    public DdosProtectionService(IpAccessRuleRepository ipRuleRepository) {
        this(ipRuleRepository, new ClientIpResolver());
    }

    private static class IpRateBucket {
        double tokens;
        long lastRefillNanos;
        final double maxBurst;
        final double refillRatePerSecond;

        IpRateBucket(double maxBurst, double refillRatePerSecond) {
            this.maxBurst = maxBurst;
            this.refillRatePerSecond = refillRatePerSecond;
            this.tokens = maxBurst;
            this.lastRefillNanos = System.nanoTime();
        }

        synchronized boolean tryAcquire() {
            long now = System.nanoTime();
            double elapsed = (now - lastRefillNanos) / 1_000_000_000.0;
            tokens = Math.min(maxBurst, tokens + elapsed * refillRatePerSecond);
            lastRefillNanos = now;

            if (tokens >= 1.0) {
                tokens -= 1.0;
                return true;
            }
            return false;
        }
    }

    private final ConcurrentHashMap<String, IpRateBucket> ipBuckets = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicInteger> ipViolations = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Instant> temporaryBans = new ConcurrentHashMap<>();

    private static final double DEFAULT_IP_RPS = 100.0;
    private static final double DEFAULT_IP_BURST = 150.0;
    private static final int VIOLATION_THRESHOLD_FOR_BAN = 10;
    private static final long BAN_DURATION_SECONDS = 900L; // 15 minutes

    public record DdosCheckResult(
        boolean allowed,
        String reason,
        boolean isBanned,
        long banRemainingSeconds
    ) {
        public static DdosCheckResult permit() {
            return new DdosCheckResult(true, "Traffic permitted", false, 0);
        }
        public static DdosCheckResult denied(String reason, boolean banned, long remaining) {
            return new DdosCheckResult(false, reason, banned, remaining);
        }
    }

    /**
     * Extracts trusted client IP, accounting for upstream proxy headers safely.
     */
    public String extractClientIp(HttpServletRequest request) {
        if (request == null) return "127.0.0.1";

        if (clientIpResolver != null) {
            return clientIpResolver.resolveClientIp(request);
        }

        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            String[] parts = xff.split(",");
            String clientIp = parts[0].trim();
            if (!clientIp.equalsIgnoreCase("unknown")) {
                return clientIp;
            }
        }

        String remote = request.getRemoteAddr();
        return (remote != null && !remote.isBlank()) ? remote : "127.0.0.1";
    }

    /**
     * Evaluate incoming client IP against dynamic rules, active temporary bans, and token bucket.
     */
    public DdosCheckResult evaluateClientIp(String clientIp, Long tenantId) {
        if (clientIp == null || clientIp.isBlank()) {
            return DdosCheckResult.permit();
        }

        // 1. Check active temporary auto-bans
        Instant banUntil = temporaryBans.get(clientIp);
        if (banUntil != null) {
            if (banUntil.isAfter(Instant.now())) {
                long remaining = banUntil.getEpochSecond() - Instant.now().getEpochSecond();
                return DdosCheckResult.denied("Client IP is temporarily banned due to excessive flood abuse", true, remaining);
            } else {
                temporaryBans.remove(clientIp);
                ipViolations.remove(clientIp);
            }
        }

        // 2. Evaluate database Allowlist and Denylist rules
        List<IpAccessRule> rules = tenantId != null
            ? ipRuleRepository.findByTenantIdAndActiveTrue(tenantId)
            : ipRuleRepository.findByTenantIdIsNullAndActiveTrue();

        for (IpAccessRule rule : rules) {
            if (matchesCidr(clientIp, rule.getCidrBlock())) {
                if (rule.getAction() == IpRuleAction.DENY) {
                    return DdosCheckResult.denied("IP explicitly blocked by security access rule: " + rule.getCidrBlock(), false, 0);
                } else if (rule.getAction() == IpRuleAction.ALLOW) {
                    return DdosCheckResult.permit(); // Explicit allowlist bypasses DDoS limiter
                }
            }
        }

        // 3. Per-IP Token Bucket Limiter
        IpRateBucket bucket = ipBuckets.computeIfAbsent(clientIp, k -> new IpRateBucket(DEFAULT_IP_BURST, DEFAULT_IP_RPS));
        if (!bucket.tryAcquire()) {
            int violations = ipViolations.computeIfAbsent(clientIp, k -> new AtomicInteger(0)).incrementAndGet();
            if (violations >= VIOLATION_THRESHOLD_FOR_BAN) {
                Instant until = Instant.now().plusSeconds(BAN_DURATION_SECONDS);
                temporaryBans.put(clientIp, until);
                log.warn("DDoS DEFENSE: Automatic temporary ban imposed on abusive IP {} for 15 minutes", clientIp);
                return DdosCheckResult.denied("Excessive request flood detected. Client IP temporarily banned for 15 minutes.", true, BAN_DURATION_SECONDS);
            }
            return DdosCheckResult.denied("IP rate limit exceeded", false, 0);
        }

        return DdosCheckResult.permit();
    }

    /**
     * Manually ban an IP.
     */
    public void banIp(String clientIp, int durationMinutes, String reason) {
        Instant until = Instant.now().plusSeconds(durationMinutes * 60L);
        temporaryBans.put(clientIp, until);
        log.warn("ADMIN MITIGATION: Banned IP {} until {} for: {}", clientIp, until, reason);
    }

    /**
     * Unban an IP.
     */
    public void unbanIp(String clientIp) {
        temporaryBans.remove(clientIp);
        ipViolations.remove(clientIp);
    }

    @Transactional
    public IpAccessRule createAccessRule(IpAccessRuleRequest request, String createdBy) {
        String uuid = "rule_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        Instant expiresAt = request.expiresInMinutes() != null && request.expiresInMinutes() > 0
            ? Instant.now().plusSeconds(request.expiresInMinutes() * 60L)
            : null;

        IpAccessRule rule = IpAccessRule.builder()
            .ruleUuid(uuid)
            .tenantId(request.tenantId())
            .websiteId(request.websiteId())
            .cidrBlock(request.cidrBlock().strip())
            .action(request.action())
            .description(request.description())
            .createdBy(createdBy != null ? createdBy : "ADMIN")
            .expiresAt(expiresAt)
            .active(true)
            .build();

        return ipRuleRepository.save(rule);
    }

    @Transactional(readOnly = true)
    public List<IpAccessRule> listRules(Long tenantId) {
        return tenantId != null
            ? ipRuleRepository.findByTenantIdAndActiveTrue(tenantId)
            : ipRuleRepository.findByActiveTrue();
    }

    @Transactional
    public void deleteRule(String ruleUuid) {
        IpAccessRule rule = ipRuleRepository.findByRuleUuid(ruleUuid)
            .orElseThrow(() -> new ResourceNotFoundException("Rule not found: " + ruleUuid));
        rule.setActive(false);
        ipRuleRepository.save(rule);
    }

    public Map<String, Instant> getActiveTemporaryBans() {
        return new HashMap<>(temporaryBans);
    }

    private boolean matchesCidr(String ip, String cidr) {
        if (cidr == null || cidr.isBlank() || ip == null) return false;
        String clean = cidr.strip();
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
