package com.smartlb.smartlb_ai.dto.developer;

public record WebhookSubscriptionCreateResult(
    WebhookSubscriptionResponse subscription,
    String rawSecret
) {}

