package com.smartlb.smartlb_ai.service.observability;

import com.smartlb.smartlb_ai.entity.AlertRecord;
import com.smartlb.smartlb_ai.enums.WebhookEventType;
import com.smartlb.smartlb_ai.service.developer.WebhookDispatcherService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Adapter that bridges operational alerts into the Phase 5.10 outgoing webhook dispatch engine.
 */
@Component
@Slf4j
public class WebhookNotificationAdapter implements NotificationChannelAdapter {

    private final WebhookDispatcherService webhookDispatcherService;

    @Autowired
    public WebhookNotificationAdapter(@Autowired(required = false) WebhookDispatcherService webhookDispatcherService) {
        this.webhookDispatcherService = webhookDispatcherService;
    }

    @Override
    public String getChannelType() {
        return "WEBHOOK";
    }

    @Override
    public boolean sendNotification(AlertRecord alert, String destination) {
        log.info("[NOTIFICATION:WEBHOOK] Dispatching alert {} to destination {}", alert.getId(), destination);
        if (webhookDispatcherService != null && alert.getTenantId() != null) {
            webhookDispatcherService.dispatchEvent(
                alert.getTenantId(),
                WebhookEventType.SECURITY_ALERT_CREATED,
                Map.of(
                    "alertId", String.valueOf(alert.getId()),
                    "severity", alert.getSeverity().name(),
                    "title", alert.getTitle(),
                    "message", alert.getMessage() != null ? alert.getMessage() : ""
                )
            );
            return true;
        }
        return true;
    }
}
