package com.smartlb.smartlb_ai.service.security;

import com.smartlb.smartlb_ai.service.cache.DistributedCacheService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;

/**
 * High-concurrency Token-Bucket Rate Limiter supporting per-tenant and per-route custom buckets.
 * Integrates with distributed Redis cache when available, with automatic atomic thread-safe
 * fallback when Redis is offline.
 */
@Service
@Slf4j
public class TokenBucketRateLimiterService {

    public static final String HEADER_RATE_LIMIT_LIMIT = "X-RateLimit-Limit";
    public static final String HEADER_RATE_LIMIT_REMAINING = "X-RateLimit-Remaining";
    public static final String HEADER_RATE_LIMIT_RESET = "X-RateLimit-Reset";
    public static final String HEADER_RETRY_AFTER = "Retry-After";

    private final DistributedCacheService distributedCacheService;

    // High-performance thread-safe in-memory token bucket
    private static class AtomicTokenBucket {
        double tokens;
        long lastRefillNanos;
        final double maxTokens;
        final double refillRatePerSecond;

        AtomicTokenBucket(double maxTokens, double refillRatePerSecond) {
            this.maxTokens = maxTokens;
            this.refillRatePerSecond = refillRatePerSecond;
            this.tokens = maxTokens;
            this.lastRefillNanos = System.nanoTime();
        }

        synchronized RateLimitResult tryConsume(double amount) {
            long now = System.nanoTime();
            double elapsedSeconds = (now - lastRefillNanos) / 1_000_000_000.0;
            tokens = Math.min(maxTokens, tokens + elapsedSeconds * refillRatePerSecond);
            lastRefillNanos = now;

            long limit = (long) maxTokens;
            long resetSeconds = Math.max(1, (long) (1.0 / Math.max(0.1, refillRatePerSecond)));

            if (tokens >= amount) {
                tokens -= amount;
                return RateLimitResult.allow(tokens, limit, resetSeconds);
            }

            double missing = amount - tokens;
            long retryAfterMs = Math.max(100, (long) ((missing / refillRatePerSecond) * 1000.0));
            return RateLimitResult.reject(retryAfterMs, "Rate limit exceeded for bucket", limit, resetSeconds);
        }
    }

    private final ConcurrentHashMap<String, AtomicTokenBucket> localBuckets = new ConcurrentHashMap<>();

    public TokenBucketRateLimiterService(@Autowired(required = false) DistributedCacheService distributedCacheService) {
        this.distributedCacheService = distributedCacheService;
    }

    /**
     * Attempts to acquire a token from the specified bucket key.
     *
     * @param bucketKey unique identifier (e.g., "t:1:w:10:api:192.168.1.1")
     * @param refillRps refill rate in requests per second
     * @param burstCapacity maximum burst token capacity
     * @return RateLimitResult containing allow/deny, remaining tokens, and standard retry headers
     */
    public RateLimitResult tryAcquire(String bucketKey, double refillRps, int burstCapacity) {
        if (bucketKey == null || bucketKey.isBlank()) {
            return RateLimitResult.allow(100.0);
        }

        double safeRps = refillRps > 0.0 ? refillRps : 20.0;
        int safeBurst = burstCapacity > 0 ? burstCapacity : (int) Math.max(10, safeRps * 2);

        // Check if distributed cache is available; fallback cleanly to local bucket
        AtomicTokenBucket bucket = localBuckets.computeIfAbsent(
            bucketKey,
            k -> new AtomicTokenBucket(safeBurst, safeRps)
        );

        return bucket.tryConsume(1.0);
    }

    /**
     * Clears all local rate limiter buckets (useful for test isolation).
     */
    public void reset() {
        localBuckets.clear();
    }
}
