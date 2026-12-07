package com.smartlb.smartlb_ai.service.security;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterServiceTest {

    private RateLimiterService rateLimiterService;

    @BeforeEach
    void setUp() {
        SmartLbProperties properties = new SmartLbProperties();
        properties.getRateLimiter().setEnabled(true);
        properties.getRateLimiter().setDefaultWebsiteRps(5.0);
        properties.getRateLimiter().setBurstMultiplier(1.0); // bucket capacity = 5 tokens

        rateLimiterService = new RateLimiterService(properties);
    }

    @Test
    void requestsWithinLimit_areAllowed() {
        Long websiteId = 99L;
        Long tenantId = 1L;

        for (int i = 0; i < 5; i++) {
            RateLimitResult result = rateLimiterService.tryAcquire(websiteId, tenantId);
            assertThat(result.allowed()).isTrue();
        }

        // 6th request immediately exceeds capacity
        RateLimitResult rejected = rateLimiterService.tryAcquire(websiteId, tenantId);
        assertThat(rejected.allowed()).isFalse();
        assertThat(rateLimiterService.getRejectionCount(websiteId)).isEqualTo(1);
    }

    @Test
    void disabledRateLimiting_allowsAllRequests() {
        SmartLbProperties properties = new SmartLbProperties();
        properties.getRateLimiter().setEnabled(false);
        RateLimiterService disabledService = new RateLimiterService(properties);

        for (int i = 0; i < 20; i++) {
            RateLimitResult result = disabledService.tryAcquire(10L, 1L);
            assertThat(result.allowed()).isTrue();
        }
    }
}
