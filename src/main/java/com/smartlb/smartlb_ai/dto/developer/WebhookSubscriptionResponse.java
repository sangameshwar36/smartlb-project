package com.smartlb.smartlb_ai.dto.developer;

import com.smartlb.smartlb_ai.enums.WebhookEventType;

import java.time.Instant;
import java.util.Set;

public record WebhookSubscriptionResponse(
    Long id,
    Long tenantId,
    String url,
    String description,
    Set<WebhookEventType> subscribedEvents,
    boolean isActive,
    int failureCount,
    Instant lastDeliveredAt,
    Instant createdAt,
    String secretPrefix
) {}

