package com.smartlb.smartlb_ai.service.routing;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Weighted Round Robin load balancing strategy.
 * Respects configured server weights (1-100) to distribute requests proportionally
 * among eligible backends.
 */
@Component
public class WeightedRoundRobinStrategyHandler implements RoutingStrategyHandler {

    private final ConcurrentHashMap<Long, AtomicInteger> positionMap = new ConcurrentHashMap<>();

    @Override
    public RoutingStrategy getStrategy() {
        return RoutingStrategy.WEIGHTED_ROUND_ROBIN;
    }

    @Override
    public BackendServer selectBackend(Long websiteId, List<BackendServer> eligibleServers) {
        if (eligibleServers == null || eligibleServers.isEmpty()) {
            return null;
        }

        if (eligibleServers.size() == 1) {
            return eligibleServers.get(0);
        }

        // Build expanded weighted list
        List<BackendServer> weightedPool = new ArrayList<>();
        for (BackendServer server : eligibleServers) {
            int weight = server.getWeight() != null ? server.getWeight() : 1;
            int effectiveWeight = Math.max(1, Math.min(weight, 100));
            for (int i = 0; i < effectiveWeight; i++) {
                weightedPool.add(server);
            }
        }

        if (weightedPool.isEmpty()) {
            return eligibleServers.get(0);
        }

        AtomicInteger indexCounter = positionMap.computeIfAbsent(
            websiteId != null ? websiteId : 0L,
            k -> new AtomicInteger(0)
        );

        int current = indexCounter.getAndIncrement();
        int index = Math.floorMod(current, weightedPool.size());
        return weightedPool.get(index);
    }
}
