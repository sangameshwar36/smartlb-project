package com.smartlb.smartlb_ai.repository;

import com.smartlb.smartlb_ai.entity.ApiKey;
import com.smartlb.smartlb_ai.entity.ApiUsageRecord;
import com.smartlb.smartlb_ai.entity.WebhookDelivery;
import com.smartlb.smartlb_ai.entity.WebhookSubscription;
import com.smartlb.smartlb_ai.enums.ApiKeyScope;
import com.smartlb.smartlb_ai.enums.WebhookDeliveryStatus;
import com.smartlb.smartlb_ai.enums.WebhookEventType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@DisplayName("Phase 5.10 Developer Repositories Integration Tests")
class Phase510RepositoryIntegrationTest {

    @Autowired private ApiKeyRepository apiKeyRepository;
    @Autowired private WebhookSubscriptionRepository subscriptionRepository;
    @Autowired private WebhookDeliveryRepository deliveryRepository;
    @Autowired private ApiUsageRecordRepository usageRecordRepository;

    @Test
    @DisplayName("ApiKeyRepository persists, finds by keyHash, and checks active count")
    void testApiKeyRepository() {
        ApiKey key = ApiKey.builder()
            .tenantId(10L)
            .userId(1L)
            .name("Analytics Script")
            .description("Nightly analytics extraction")
            .keyPrefix("slb_live_test1234...")
            .keyHash("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
            .rateLimitRps(50.0)
            .revoked(false)
            .build();
        key.setScopeSet(Set.of(ApiKeyScope.ANALYTICS_READ, ApiKeyScope.WEBSITE_READ));

        apiKeyRepository.save(key);

        Optional<ApiKey> found = apiKeyRepository.findByKeyHash("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("Analytics Script");
        assertThat(found.get().hasScope(ApiKeyScope.ANALYTICS_READ)).isTrue();
        assertThat(found.get().hasScope(ApiKeyScope.WEBSITE_READ)).isTrue();

        long activeCount = apiKeyRepository.countByTenantIdAndRevokedFalse(10L);
        assertThat(activeCount).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("WebhookSubscriptionRepository persists and filters by tenant and active status")
    void testWebhookSubscriptionRepository() {
        WebhookSubscription sub = WebhookSubscription.builder()
            .tenantId(10L)
            .url("https://api.acme.com/webhooks/smartlb")
            .secret("whsec_testsecret123")
            .description("Primary alert webhook")
            .isActive(true)
            .failureCount(0)
            .build();
        sub.setEventSet(Set.of(WebhookEventType.BACKEND_FAILED, WebhookEventType.BACKEND_RECOVERED));

        subscriptionRepository.save(sub);

        var activeSubs = subscriptionRepository.findByTenantIdAndIsActiveTrue(10L);
        assertThat(activeSubs).isNotEmpty();
        assertThat(activeSubs.get(0).isSubscribedTo(WebhookEventType.BACKEND_FAILED)).isTrue();
    }

    @Test
    @DisplayName("WebhookDeliveryRepository persists delivery outcome and queries status")
    void testWebhookDeliveryRepository() {
        WebhookDelivery delivery = WebhookDelivery.builder()
            .subscriptionId(1L)
            .tenantId(10L)
            .eventId("evt_test_999")
            .eventType(WebhookEventType.BACKEND_FAILED)
            .payloadJson("{\"event\":\"backend.failed\"}")
            .status(WebhookDeliveryStatus.SUCCESS)
            .httpStatusCode(200)
            .responseBody("{\"received\":true}")
            .attemptCount(1)
            .deliveredAt(Instant.now())
            .build();

        deliveryRepository.save(delivery);

        long successCount = deliveryRepository.countByTenantIdAndStatus(10L, WebhookDeliveryStatus.SUCCESS);
        assertThat(successCount).isGreaterThanOrEqualTo(1);

        Page<WebhookDelivery> page = deliveryRepository.findByTenantId(10L, PageRequest.of(0, 10));
        assertThat(page.getTotalElements()).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("ApiUsageRecordRepository tracks API telemetry and rate limit violations")
    void testApiUsageRecordRepository() {
        ApiUsageRecord record = ApiUsageRecord.builder()
            .tenantId(10L)
            .apiKeyId(5L)
            .endpoint("/api/v1/websites")
            .httpMethod("GET")
            .httpStatus(200)
            .latencyMs(45)
            .rateLimitExceeded(false)
            .timestamp(Instant.now())
            .build();

        usageRecordRepository.save(record);

        long count = usageRecordRepository.countByTenantIdAndTimestampAfter(10L, Instant.now().minusSeconds(3600));
        assertThat(count).isGreaterThanOrEqualTo(1);
    }
}

