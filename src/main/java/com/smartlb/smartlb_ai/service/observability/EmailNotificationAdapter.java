package com.smartlb.smartlb_ai.service.observability;

import com.smartlb.smartlb_ai.entity.AlertRecord;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Adapter for operational alert email notifications.
 */
@Component
@Slf4j
public class EmailNotificationAdapter implements NotificationChannelAdapter {

    @Override
    public String getChannelType() {
        return "EMAIL";
    }

    @Override
    public boolean sendNotification(AlertRecord alert, String destination) {
        log.info("[NOTIFICATION:EMAIL] Sent to {} - [{}] {}: {}",
            destination, alert.getSeverity(), alert.getTitle(), alert.getMessage());
        return true;
    }
}

