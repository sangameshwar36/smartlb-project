package com.smartlb.smartlb_ai.service.security;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Token-bucket rate limiter enforcing per-tenant and per-website throughput limits.
 * Identifies high-frequency request bursts and suspicious request patterns.
 */
@Service
public class RateLimiterService {

    private final SmartLbProperties properties;

    private static class TokenBucket {
        double tokens;
        long lastRefillNanos;
        final double maxTokens;
        final double refillRatePerSecond;

        TokenBucket(double maxTokens, double refillRatePerSecond) {
            this.maxTokens = maxTokens;
            this.refillRatePerSecond = refillRatePerSecond;
            this.tokens = maxTokens;
            this.lastRefillNanos = System.nanoTime();
        }

        synchronized boolean tryConsume(double amount) {
            long now = System.nanoTime();
            double elapsedSeconds = (now - lastRefillNanos) / 1_000_000_000.0;
            tokens = Math.min(maxTokens, tokens + elapsedSeconds * refillRatePerSecond);
            lastRefillNanos = now;

            if (tokens >= amount) {
                tokens -= amount;
                return true;
            }
            return false;
        }

        synchronized double getRemaining() {
            return tokens;
        }
    }

    private final ConcurrentHashMap<String, TokenBucket> buckets = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicLong> rejectionCounters = new ConcurrentHashMap<>();

    public RateLimiterService(SmartLbProperties properties) {
        this.properties = properties;
    }

    public RateLimitResult tryAcquire(Long websiteId, Long tenantId) {
        return checkLimit(tenantId, websiteId);
    }

    /**
     * Evaluate rate limit for a specific website under a tenant.
     */
    public RateLimitResult checkLimit(Long tenantId, Long websiteId) {
        if (!properties.getRateLimiter().isEnabled() || websiteId == null) {
            return RateLimitResult.allow(100.0);
        }

        String key = "w:" + websiteId;
        double rps = properties.getRateLimiter().getDefaultWebsiteRps();
        double maxBurst = rps * properties.getRateLimiter().getBurstMultiplier();

        TokenBucket bucket = buckets.computeIfAbsent(
            key, k -> new TokenBucket(maxBurst, rps)
        );

        boolean allowed = bucket.tryConsume(1.0);
        if (allowed) {
            return RateLimitResult.allow(bucket.getRemaining());
        }

        long rejectedCount = rejectionCounters.computeIfAbsent(key, k -> new AtomicLong(0)).incrementAndGet();
        long retryAfterMs = (long) ((1.0 / rps) * 1000);
        return RateLimitResult.reject(
            retryAfterMs,
            "Rate limit of " + rps + " RPS exceeded for website " + websiteId + " (rejected count: " + rejectedCount + ")"
        );
    }

    /**
     * Check if a website has experienced sustained excessive rate rejections.
     */
    public long getRejectionCount(Long websiteId) {
        if (websiteId == null) return 0;
        AtomicLong counter = rejectionCounters.get("w:" + websiteId);
        return counter != null ? counter.get() : 0;
    }

    /**
     * Reset rejection counter after incident evaluation.
     */
    public void resetRejectionCount(Long websiteId) {
        if (websiteId != null) {
            rejectionCounters.remove("w:" + websiteId);
        }
    }

    /**
     * Evaluate rate limit for a specific programmatic API Key.
     */
    public RateLimitResult checkApiKeyLimit(Long apiKeyId, Double customRps) {
        if (apiKeyId == null) {
            return RateLimitResult.allow(100.0, 100, 1);
        }

        double rps = (customRps != null && customRps > 0) ? customRps : 50.0;
        double maxBurst = rps * 2.0;
        String key = "apk:" + apiKeyId;

        TokenBucket bucket = buckets.computeIfAbsent(
            key, k -> new TokenBucket(maxBurst, rps)
        );

        boolean allowed = bucket.tryConsume(1.0);
        long limit = (long) maxBurst;
        double remaining = bucket.getRemaining();

        if (allowed) {
            return RateLimitResult.allow(remaining, limit, 1);
        }

        long rejectedCount = rejectionCounters.computeIfAbsent(key, k -> new AtomicLong(0)).incrementAndGet();
        long retryAfterMs = (long) ((1.0 / rps) * 1000);
        return RateLimitResult.reject(
            retryAfterMs,
            "API key rate limit of " + rps + " RPS exceeded (rejection count: " + rejectedCount + ")",
            limit,
            Math.max(1, retryAfterMs / 1000)
        );
    }

    /**
     * Evaluate rate limit for a tenant based on their active subscription plan tier.
     */
    public RateLimitResult checkTenantApiLimit(Long tenantId, String planKey) {
        if (tenantId == null) {
            return RateLimitResult.allow(50.0, 50, 1);
        }

        double rps;
        if (planKey != null && planKey.equalsIgnoreCase("enterprise")) {
            rps = 1000.0;
        } else if (planKey != null && planKey.equalsIgnoreCase("professional")) {
            rps = 200.0;
        } else if (planKey != null && planKey.equalsIgnoreCase("starter")) {
            rps = 50.0;
        } else {
            rps = 10.0; // Free plan default
        }

        double maxBurst = rps * 2.0;
        String key = "tnt_api:" + tenantId;

        TokenBucket bucket = buckets.computeIfAbsent(
            key, k -> new TokenBucket(maxBurst, rps)
        );

        boolean allowed = bucket.tryConsume(1.0);
        long limit = (long) maxBurst;
        double remaining = bucket.getRemaining();

        if (allowed) {
            return RateLimitResult.allow(remaining, limit, 1);
        }

        long retryAfterMs = (long) ((1.0 / rps) * 1000);
        return RateLimitResult.reject(
            retryAfterMs,
            "Tenant API rate limit of " + rps + " RPS exceeded for tier " + (planKey != null ? planKey : "free"),
            limit,
            Math.max(1, retryAfterMs / 1000)
        );
    }
}
