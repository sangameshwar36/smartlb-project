package com.smartlb.smartlb_ai.service.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Phase 7.2 — TokenBucketRateLimiterService Unit Tests")
class TokenBucketRateLimiterServiceTest {

    private TokenBucketRateLimiterService rateLimiterService;

    @BeforeEach
    void setUp() {
        rateLimiterService = new TokenBucketRateLimiterService(null);
        rateLimiterService.reset();
    }

    @Test
    @DisplayName("Should permit requests within burst capacity and reject upon exhaustion")
    void testBurstAndExhaustion() {
        String bucketKey = "test:tenant:1:api";
        double refillRps = 2.0;
        int burstCapacity = 3;

        // Consume 3 tokens (burst)
        RateLimitResult r1 = rateLimiterService.tryAcquire(bucketKey, refillRps, burstCapacity);
        RateLimitResult r2 = rateLimiterService.tryAcquire(bucketKey, refillRps, burstCapacity);
        RateLimitResult r3 = rateLimiterService.tryAcquire(bucketKey, refillRps, burstCapacity);

        assertThat(r1.allowed()).isTrue();
        assertThat(r2.allowed()).isTrue();
        assertThat(r3.allowed()).isTrue();

        // 4th request must be rejected (exhausted)
        RateLimitResult r4 = rateLimiterService.tryAcquire(bucketKey, refillRps, burstCapacity);
        assertThat(r4.allowed()).isFalse();
        assertThat(r4.retryAfterMs()).isGreaterThan(0);
        assertThat(r4.limit()).isEqualTo(3);
    }

    @Test
    @DisplayName("Should refill tokens over time")
    void testTokenRefillOverTime() throws Exception {
        String bucketKey = "test:refill";
        double refillRps = 100.0; // High rate for fast test
        int burstCapacity = 2;

        rateLimiterService.tryAcquire(bucketKey, refillRps, burstCapacity);
        rateLimiterService.tryAcquire(bucketKey, refillRps, burstCapacity);

        // Exhausted
        RateLimitResult exhausted = rateLimiterService.tryAcquire(bucketKey, refillRps, burstCapacity);
        assertThat(exhausted.allowed()).isFalse();

        // Wait 30ms for at least 2 tokens to refill
        Thread.sleep(30);

        RateLimitResult refilled = rateLimiterService.tryAcquire(bucketKey, refillRps, burstCapacity);
        assertThat(refilled.allowed()).isTrue();
    }
}
