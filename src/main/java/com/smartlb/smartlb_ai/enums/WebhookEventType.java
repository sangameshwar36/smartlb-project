package com.smartlb.smartlb_ai.enums;

/**
 * Real-time event types dispatched to tenant webhook endpoints.
 */
public enum WebhookEventType {
    BACKEND_HEALTH_CHANGED("backend.health.changed"),
    BACKEND_FAILED("backend.failed"),
    BACKEND_RECOVERED("backend.recovered"),
    WEBSITE_CREATED("website.created"),
    WEBSITE_UPDATED("website.updated"),
    ROUTING_STRATEGY_CHANGED("routing.strategy.changed"),
    SCALING_STARTED("scaling.started"),
    SCALING_COMPLETED("scaling.completed"),
    SCALING_FAILED("scaling.failed"),
    SECURITY_ALERT_CREATED("security.alert.created"),
    BILLING_PAYMENT_SUCCEEDED("billing.payment.succeeded"),
    BILLING_PAYMENT_FAILED("billing.payment.failed");

    private final String eventName;

    WebhookEventType(String eventName) {
        this.eventName = eventName;
    }

    public String getEventName() {
        return eventName;
    }

    public static WebhookEventType fromEventName(String eventName) {
        if (eventName == null) return null;
        for (WebhookEventType type : values()) {
            if (type.eventName.equalsIgnoreCase(eventName) || type.name().equalsIgnoreCase(eventName)) {
                return type;
            }
        }
        return null;
    }
}

