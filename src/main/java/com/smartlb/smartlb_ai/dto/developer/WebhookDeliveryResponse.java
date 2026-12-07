package com.smartlb.smartlb_ai.dto.developer;

import com.smartlb.smartlb_ai.enums.WebhookDeliveryStatus;
import com.smartlb.smartlb_ai.enums.WebhookEventType;

import java.time.Instant;

public record WebhookDeliveryResponse(
    Long id,
    Long subscriptionId,
    Long tenantId,
    String eventId,
    WebhookEventType eventType,
    String payloadJson,
    WebhookDeliveryStatus status,
    Integer httpStatusCode,
    String responseBody,
    int attemptCount,
    Instant createdAt,
    Instant deliveredAt
) {}

