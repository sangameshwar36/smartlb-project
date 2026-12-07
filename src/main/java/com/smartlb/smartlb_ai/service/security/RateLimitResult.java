package com.smartlb.smartlb_ai.service.security;

/**
 * Result of rate limiting evaluation.
 */
public record RateLimitResult(
    boolean allowed,
    double remainingTokens,
    long retryAfterMs,
    String reason,
    long limit,
    long resetSeconds
) {
    public RateLimitResult(boolean allowed, double remainingTokens, long retryAfterMs, String reason) {
        this(
            allowed,
            remainingTokens,
            retryAfterMs,
            reason,
            (long) Math.max(10, remainingTokens + 1),
            Math.max(1, retryAfterMs / 1000)
        );
    }

    public static RateLimitResult allow(double remainingTokens) {
        return new RateLimitResult(true, remainingTokens, 0, "Request within rate limits", (long) remainingTokens + 1, 1);
    }

    public static RateLimitResult allow(double remainingTokens, long limit, long resetSeconds) {
        return new RateLimitResult(true, remainingTokens, 0, "Request within rate limits", limit, resetSeconds);
    }

    public static RateLimitResult reject(long retryAfterMs, String reason) {
        return new RateLimitResult(false, 0.0, retryAfterMs, reason, 100, Math.max(1, retryAfterMs / 1000));
    }

    public static RateLimitResult reject(long retryAfterMs, String reason, long limit, long resetSeconds) {
        return new RateLimitResult(false, 0.0, retryAfterMs, reason, limit, resetSeconds);
    }
}
