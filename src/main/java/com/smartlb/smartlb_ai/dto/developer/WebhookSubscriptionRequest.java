package com.smartlb.smartlb_ai.dto.developer;

import com.smartlb.smartlb_ai.enums.WebhookEventType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record WebhookSubscriptionRequest(
    @NotBlank(message = "Webhook URL is required")
    @Pattern(regexp = "^https?://.*", message = "Webhook URL must be valid HTTP or HTTPS")
    @Size(max = 500, message = "URL must not exceed 500 characters")
    String url,

    @Size(max = 255, message = "Description must not exceed 255 characters")
    String description,

    @NotEmpty(message = "At least one event type must be selected")
    Set<WebhookEventType> subscribedEvents
) {}

