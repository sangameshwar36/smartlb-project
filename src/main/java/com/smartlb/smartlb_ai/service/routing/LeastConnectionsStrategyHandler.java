package com.smartlb.smartlb_ai.service.routing;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Least Connections load balancing strategy.
 * Selects the eligible backend server currently serving the lowest number of active in-flight requests.
 * Breaks ties across servers with identical active request counts using a rotating round-robin index.
 */
@Component
public class LeastConnectionsStrategyHandler implements RoutingStrategyHandler {

    private final BackendStateTracker backendStateTracker;
    private final ConcurrentHashMap<Long, AtomicInteger> tieBreakerMap = new ConcurrentHashMap<>();

    public LeastConnectionsStrategyHandler(BackendStateTracker backendStateTracker) {
        this.backendStateTracker = backendStateTracker;
    }

    @Override
    public RoutingStrategy getStrategy() {
        return RoutingStrategy.LEAST_CONNECTIONS;
    }

    @Override
    public BackendServer selectBackend(Long websiteId, List<BackendServer> eligibleServers) {
        if (eligibleServers == null || eligibleServers.isEmpty()) {
            return null;
        }

        if (eligibleServers.size() == 1) {
            return eligibleServers.get(0);
        }

        int minActive = Integer.MAX_VALUE;
        List<BackendServer> candidates = new ArrayList<>();

        for (BackendServer server : eligibleServers) {
            backendStateTracker.getOrCreate(server);
            int active = backendStateTracker.getActiveRequests(server.getId());
            if (active < minActive) {
                minActive = active;
                candidates.clear();
                candidates.add(server);
            } else if (active == minActive) {
                candidates.add(server);
            }
        }

        if (candidates.size() == 1) {
            return candidates.get(0);
        }

        // Break ties with round-robin rotation
        AtomicInteger tieBreaker = tieBreakerMap.computeIfAbsent(
            websiteId != null ? websiteId : 0L,
            k -> new AtomicInteger(0)
        );

        int current = tieBreaker.getAndIncrement();
        int index = Math.floorMod(current, candidates.size());
        return candidates.get(index);
    }
}
