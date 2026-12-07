package com.smartlb.smartlb_ai.entity;

import com.smartlb.smartlb_ai.enums.WebhookEventType;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Tenant webhook registration receiving real-time asynchronous notifications.
 */
@Entity
@Table(
    name = "webhook_subscriptions",
    indexes = {
        @Index(name = "idx_webhook_subs_tenant", columnList = "tenant_id"),
        @Index(name = "idx_webhook_subs_active", columnList = "is_active")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WebhookSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "url", nullable = false, length = 500)
    private String url;

    @Column(name = "secret", nullable = false, length = 100)
    private String secret;

    @Column(name = "description", length = 255)
    private String description;

    @Column(name = "subscribed_events", nullable = false, length = 1000)
    private String subscribedEvents;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private boolean isActive = true;

    @Column(name = "failure_count", nullable = false)
    @Builder.Default
    private int failureCount = 0;

    @Column(name = "last_delivered_at")
    private Instant lastDeliveredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Set<WebhookEventType> getEventSet() {
        if (subscribedEvents == null || subscribedEvents.isBlank()) {
            return Collections.emptySet();
        }
        return Arrays.stream(subscribedEvents.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .map(WebhookEventType::valueOf)
            .collect(Collectors.toSet());
    }

    public void setEventSet(Set<WebhookEventType> eventSet) {
        if (eventSet == null || eventSet.isEmpty()) {
            this.subscribedEvents = "";
        } else {
            this.subscribedEvents = eventSet.stream()
                .map(Enum::name)
                .collect(Collectors.joining(","));
        }
    }

    public boolean isSubscribedTo(WebhookEventType eventType) {
        return getEventSet().contains(eventType);
    }
}

