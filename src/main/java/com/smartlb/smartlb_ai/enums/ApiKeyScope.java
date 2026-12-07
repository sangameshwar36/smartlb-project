package com.smartlb.smartlb_ai.enums;

/**
 * Granular permission scopes assigned to programmatic API keys.
 */
public enum ApiKeyScope {
    WEBSITE_READ("Read access to websites and host configurations"),
    WEBSITE_WRITE("Create, update, and manage websites"),
    BACKEND_READ("Read access to backend servers and health telemetry"),
    BACKEND_WRITE("Register, toggle, and manage backend servers"),
    ANALYTICS_READ("Read access to traffic metrics and analytics"),
    ROUTING_READ("Read access to routing policies and weights"),
    ROUTING_WRITE("Configure routing algorithms and traffic policies"),
    SCALING_READ("Read access to auto-scaling telemetry and policies"),
    SCALING_WRITE("Trigger scaling actions and update scaling rules"),
    BILLING_READ("Read access to subscription details and usage metering");

    private final String description;

    ApiKeyScope(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}

