package com.smartlb.smartlb_ai.service.observability;

import com.smartlb.smartlb_ai.entity.AlertRecord;

/**
 * Strategy interface for multi-channel operational alert notification delivery.
 */
public interface NotificationChannelAdapter {

    /**
     * Unique identifier for the notification channel (e.g. EMAIL, WEBHOOK, SLACK).
     */
    String getChannelType();

    /**
     * Dispatches an alert notification to the target recipient or endpoint.
     *
     * @param alert The operational or SLA alert record
     * @param destination Target email address, webhook URL, or Slack incoming webhook
     * @return true if successfully dispatched
     */
    boolean sendNotification(AlertRecord alert, String destination);
}

