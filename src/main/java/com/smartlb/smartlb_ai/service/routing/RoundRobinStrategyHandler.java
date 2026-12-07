package com.smartlb.smartlb_ai.service.routing;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Round Robin load balancing strategy.
 * Cycles uniformly through eligible backend servers using a thread-safe atomic counter per website.
 */
@Component
public class RoundRobinStrategyHandler implements RoutingStrategyHandler {

    private final ConcurrentHashMap<Long, AtomicInteger> positionMap = new ConcurrentHashMap<>();

    @Override
    public RoutingStrategy getStrategy() {
        return RoutingStrategy.ROUND_ROBIN;
    }

    @Override
    public BackendServer selectBackend(Long websiteId, List<BackendServer> eligibleServers) {
        if (eligibleServers == null || eligibleServers.isEmpty()) {
            return null;
        }

        if (eligibleServers.size() == 1) {
            return eligibleServers.get(0);
        }

        AtomicInteger indexCounter = positionMap.computeIfAbsent(
            websiteId != null ? websiteId : 0L,
            k -> new AtomicInteger(0)
        );

        int current = indexCounter.getAndIncrement();
        // Handle overflow safely
        int index = Math.floorMod(current, eligibleServers.size());
        return eligibleServers.get(index);
    }
}
