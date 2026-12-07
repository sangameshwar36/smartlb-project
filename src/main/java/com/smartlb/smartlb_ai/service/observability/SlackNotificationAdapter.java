package com.smartlb.smartlb_ai.service.observability;

import com.smartlb.smartlb_ai.entity.AlertRecord;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Adapter for Slack incoming webhook operational notifications.
 */
@Component
@Slf4j
public class SlackNotificationAdapter implements NotificationChannelAdapter {

    @Override
    public String getChannelType() {
        return "SLACK";
    }

    @Override
    public boolean sendNotification(AlertRecord alert, String destination) {
        log.info("[NOTIFICATION:SLACK] Webhook {} - [{}] {}: {}",
            destination, alert.getSeverity(), alert.getTitle(), alert.getMessage());
        return true;
    }
}

