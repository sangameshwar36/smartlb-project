package com.smartlb.smartlb_ai.service.developer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.dto.developer.*;
import com.smartlb.smartlb_ai.entity.WebhookDelivery;
import com.smartlb.smartlb_ai.entity.WebhookSubscription;
import com.smartlb.smartlb_ai.enums.AuditCategory;
import com.smartlb.smartlb_ai.enums.AuditStatus;
import com.smartlb.smartlb_ai.enums.WebhookDeliveryStatus;
import com.smartlb.smartlb_ai.enums.WebhookEventType;
import com.smartlb.smartlb_ai.exception.ResourceNotFoundException;
import com.smartlb.smartlb_ai.repository.WebhookDeliveryRepository;
import com.smartlb.smartlb_ai.repository.WebhookSubscriptionRepository;
import com.smartlb.smartlb_ai.service.governance.AuditLoggingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;

@Service
@Slf4j
public class WebhookDispatcherService {

    private static final String SECRET_PREFIX = "whsec_";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int TIMEOUT_MS = 5000;
    private static final int MAX_ATTEMPTS = 3;

    private final WebhookSubscriptionRepository subscriptionRepository;
    private final WebhookDeliveryRepository deliveryRepository;
    private final WebhookSignatureService signatureService;
    private final WebhookSsrfValidator ssrfValidator;
    private final AuditLoggingService auditLoggingService;
    private final ObjectMapper objectMapper;

    @Autowired
    public WebhookDispatcherService(
        WebhookSubscriptionRepository subscriptionRepository,
        WebhookDeliveryRepository deliveryRepository,
        WebhookSignatureService signatureService,
        WebhookSsrfValidator ssrfValidator,
        @Autowired(required = false) AuditLoggingService auditLoggingService,
        @Autowired(required = false) ObjectMapper objectMapper
    ) {
        this.subscriptionRepository = subscriptionRepository;
        this.deliveryRepository = deliveryRepository;
        this.signatureService = signatureService;
        this.ssrfValidator = ssrfValidator;
        this.auditLoggingService = auditLoggingService;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper().findAndRegisterModules();
    }

    @Transactional
    public WebhookSubscriptionCreateResult createSubscription(Long tenantId, String userEmail, WebhookSubscriptionRequest req) {
        // Validate URL against SSRF
        ssrfValidator.validateUrl(req.url());

        // Generate HMAC signing secret
        byte[] secretBytes = new byte[32];
        SECURE_RANDOM.nextBytes(secretBytes);
        String rawSecret = SECRET_PREFIX + HexFormat.of().formatHex(secretBytes);

        WebhookSubscription sub = WebhookSubscription.builder()
            .tenantId(tenantId)
            .url(req.url().trim())
            .secret(rawSecret)
            .description(req.description())
            .isActive(true)
            .failureCount(0)
            .build();

        sub.setEventSet(req.subscribedEvents());
        WebhookSubscription saved = subscriptionRepository.save(sub);

        log.info("[WEBHOOK CREATED] id={} tenantId={} url={}", saved.getId(), tenantId, saved.getUrl());

        if (auditLoggingService != null) {
            auditLoggingService.logEvent(
                AuditCategory.SECURITY,
                "WEBHOOK_CREATED",
                userEmail != null ? userEmail : "SYSTEM",
                "USER",
                null,
                tenantId,
                "WebhookSubscription",
                String.valueOf(saved.getId()),
                AuditStatus.SUCCESS,
                Map.of("url", saved.getUrl(), "events", saved.getSubscribedEvents()),
                null,
                null
            );
        }

        return new WebhookSubscriptionCreateResult(toResponse(saved), rawSecret);
    }

    @Transactional
    public WebhookSubscriptionResponse updateSubscription(Long id, Long tenantId, WebhookSubscriptionRequest req) {
        WebhookSubscription sub = subscriptionRepository.findByIdAndTenantId(id, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Webhook subscription not found with id: " + id));

        ssrfValidator.validateUrl(req.url());

        sub.setUrl(req.url().trim());
        sub.setDescription(req.description());
        sub.setEventSet(req.subscribedEvents());

        WebhookSubscription saved = subscriptionRepository.save(sub);
        return toResponse(saved);
    }

    @Transactional
    public void deleteSubscription(Long id, Long tenantId) {
        WebhookSubscription sub = subscriptionRepository.findByIdAndTenantId(id, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Webhook subscription not found with id: " + id));
        subscriptionRepository.delete(sub);
        log.info("[WEBHOOK DELETED] id={} tenantId={}", id, tenantId);
    }

    public List<WebhookSubscriptionResponse> getSubscriptions(Long tenantId) {
        return subscriptionRepository.findByTenantId(tenantId).stream().map(this::toResponse).toList();
    }

    public WebhookSubscriptionResponse getSubscriptionById(Long id, Long tenantId) {
        return subscriptionRepository.findByIdAndTenantId(id, tenantId)
            .map(this::toResponse)
            .orElseThrow(() -> new ResourceNotFoundException("Webhook subscription not found with id: " + id));
    }

    public Page<WebhookDeliveryResponse> getDeliveries(Long tenantId, Pageable pageable) {
        return deliveryRepository.findByTenantId(tenantId, pageable).map(this::toDeliveryResponse);
    }

    /**
     * Asynchronously dispatch a domain event to all subscribed webhook destinations for a tenant.
     */
    public CompletableFuture<Void> dispatchEvent(Long tenantId, WebhookEventType eventType, Object eventData) {
        return CompletableFuture.runAsync(() -> {
            try {
                List<WebhookSubscription> subscriptions = subscriptionRepository.findByTenantIdAndIsActiveTrue(tenantId);
                if (subscriptions.isEmpty()) {
                    return;
                }

                String eventId = "evt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                Map<String, Object> payloadMap = new LinkedHashMap<>();
                payloadMap.put("id", eventId);
                payloadMap.put("type", eventType.getEventName());
                payloadMap.put("createdAt", Instant.now().toString());
                payloadMap.put("tenantId", tenantId);
                payloadMap.put("data", eventData);

                String payloadJson = objectMapper.writeValueAsString(payloadMap);

                for (WebhookSubscription sub : subscriptions) {
                    if (sub.isSubscribedTo(eventType)) {
                        deliverPayload(sub, eventId, eventType, payloadJson, 1);
                    }
                }
            } catch (Exception e) {
                log.error("Failed to process webhook event dispatch for tenant {}: {}", tenantId, e.getMessage(), e);
            }
        });
    }

    /**
     * Send an immediate test ping event to verify webhook connectivity.
     */
    @Transactional
    public WebhookDeliveryResponse sendTestPing(Long subscriptionId, Long tenantId) {
        WebhookSubscription sub = subscriptionRepository.findByIdAndTenantId(subscriptionId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Webhook subscription not found with id: " + subscriptionId));

        String eventId = "evt_test_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Map<String, Object> testPayload = Map.of(
            "id", eventId,
            "type", "test.ping",
            "createdAt", Instant.now().toString(),
            "tenantId", tenantId,
            "message", "SmartLB-AI Webhook Connectivity Test"
        );

        try {
            String payloadJson = objectMapper.writeValueAsString(testPayload);
            WebhookDelivery delivery = deliverPayload(sub, eventId, WebhookEventType.BACKEND_HEALTH_CHANGED, payloadJson, 1);
            return toDeliveryResponse(delivery);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize test ping: " + e.getMessage(), e);
        }
    }

    /**
     * Manually retry a failed delivery.
     */
    @Transactional
    public WebhookDeliveryResponse manualRetry(Long deliveryId, Long tenantId) {
        WebhookDelivery delivery = deliveryRepository.findByIdAndTenantId(deliveryId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Webhook delivery not found with id: " + deliveryId));

        WebhookSubscription sub = subscriptionRepository.findByIdAndTenantId(delivery.getSubscriptionId(), tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("Parent subscription not found for delivery: " + deliveryId));

        WebhookDelivery updated = deliverPayload(
            sub,
            delivery.getEventId(),
            delivery.getEventType(),
            delivery.getPayloadJson(),
            delivery.getAttemptCount() + 1
        );

        return toDeliveryResponse(updated);
    }

    public WebhookDelivery deliverPayload(
        WebhookSubscription sub,
        String eventId,
        WebhookEventType eventType,
        String payloadJson,
        int attempt
    ) {
        WebhookDelivery delivery = WebhookDelivery.builder()
            .subscriptionId(sub.getId())
            .tenantId(sub.getTenantId())
            .eventId(eventId)
            .eventType(eventType)
            .payloadJson(payloadJson)
            .attemptCount(attempt)
            .status(WebhookDeliveryStatus.PENDING)
            .build();

        try {
            // Check SSRF immediately before dispatch
            ssrfValidator.validateUrl(sub.getUrl());

            String signatureHeader = signatureService.generateSignatureHeader(payloadJson, sub.getSecret());
            long timestamp = Instant.now().getEpochSecond();

            URL url = URI.create(sub.getUrl()).toURL();
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("User-Agent", "SmartLB-Webhook/1.0");
            conn.setRequestProperty("X-SmartLB-Event-Id", eventId);
            conn.setRequestProperty("X-SmartLB-Event-Type", eventType.getEventName());
            conn.setRequestProperty("X-SmartLB-Timestamp", String.valueOf(timestamp));
            conn.setRequestProperty("X-SmartLB-Signature", signatureHeader);

            try (OutputStream os = conn.getOutputStream()) {
                os.write(payloadJson.getBytes(StandardCharsets.UTF_8));
            }

            int responseCode = conn.getResponseCode();
            delivery.setHttpStatusCode(responseCode);

            String responseSnippet = "";
            try (InputStream is = (responseCode >= 200 && responseCode < 400) ? conn.getInputStream() : conn.getErrorStream()) {
                if (is != null) {
                    byte[] buf = is.readNBytes(512);
                    responseSnippet = new String(buf, StandardCharsets.UTF_8);
                }
            }
            delivery.setResponseBody(responseSnippet);

            if (responseCode >= 200 && responseCode < 300) {
                delivery.setStatus(WebhookDeliveryStatus.SUCCESS);
                delivery.setDeliveredAt(Instant.now());
                sub.setFailureCount(0);
                sub.setLastDeliveredAt(Instant.now());
                log.info("[WEBHOOK SUCCESS] subId={} eventId={} code={}", sub.getId(), eventId, responseCode);
            } else {
                delivery.setStatus(WebhookDeliveryStatus.FAILED);
                sub.setFailureCount(sub.getFailureCount() + 1);
                log.warn("[WEBHOOK FAILED] subId={} eventId={} code={}", sub.getId(), eventId, responseCode);
            }

            conn.disconnect();
        } catch (Exception e) {
            log.warn("[WEBHOOK ERROR] subId={} eventId={} err={}", sub.getId(), eventId, e.getMessage());
            delivery.setStatus(WebhookDeliveryStatus.FAILED);
            delivery.setResponseBody("Error: " + e.getMessage());
            sub.setFailureCount(sub.getFailureCount() + 1);
        }

        subscriptionRepository.save(sub);
        return deliveryRepository.save(delivery);
    }

    public WebhookSubscriptionResponse toResponse(WebhookSubscription sub) {
        String prefix = sub.getSecret() != null && sub.getSecret().length() >= 12
            ? sub.getSecret().substring(0, 12) + "..."
            : "whsec_***";

        return new WebhookSubscriptionResponse(
            sub.getId(),
            sub.getTenantId(),
            sub.getUrl(),
            sub.getDescription(),
            sub.getEventSet(),
            sub.isActive(),
            sub.getFailureCount(),
            sub.getLastDeliveredAt(),
            sub.getCreatedAt(),
            prefix
        );
    }

    public WebhookDeliveryResponse toDeliveryResponse(WebhookDelivery d) {
        return new WebhookDeliveryResponse(
            d.getId(),
            d.getSubscriptionId(),
            d.getTenantId(),
            d.getEventId(),
            d.getEventType(),
            d.getPayloadJson(),
            d.getStatus(),
            d.getHttpStatusCode(),
            d.getResponseBody(),
            d.getAttemptCount(),
            d.getCreatedAt(),
            d.getDeliveredAt()
        );
    }
}

