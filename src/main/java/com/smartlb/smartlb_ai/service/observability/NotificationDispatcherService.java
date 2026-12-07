package com.smartlb.smartlb_ai.service.observability;

import com.smartlb.smartlb_ai.entity.AlertRecord;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dispatches operational alerts across registered notification adapters.
 */
@Service
@Slf4j
public class NotificationDispatcherService {

    private final Map<String, NotificationChannelAdapter> adapters = new HashMap<>();

    public NotificationDispatcherService(List<NotificationChannelAdapter> adapterList) {
        if (adapterList != null) {
            for (NotificationChannelAdapter adapter : adapterList) {
                adapters.put(adapter.getChannelType().toUpperCase(), adapter);
            }
        }
    }

    /**
     * Broadcasts an alert to a specific channel.
     */
    public boolean dispatch(String channel, AlertRecord alert, String destination) {
        if (channel == null || alert == null || destination == null) {
            return false;
        }

        NotificationChannelAdapter adapter = adapters.get(channel.toUpperCase().trim());
        if (adapter == null) {
            log.warn("No registered notification adapter found for channel: {}", channel);
            return false;
        }

        try {
            return adapter.sendNotification(alert, destination);
        } catch (Exception e) {
            log.error("Failed to dispatch alert {} via channel {}: {}", alert.getId(), channel, e.getMessage());
            return false;
        }
    }

    public List<String> getSupportedChannels() {
        return List.copyOf(adapters.keySet());
    }
}

