package com.smartlb.smartlb_ai.service.routing;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;

import java.util.List;

/**
 * Strategy interface for load balancing algorithms selecting an eligible backend server.
 */
public interface RoutingStrategyHandler {

    /**
     * The routing strategy handled by this implementation.
     */
    RoutingStrategy getStrategy();

    /**
     * Selects an eligible backend server from the given candidate list.
     *
     * @param websiteId the website ID being routed to (for per-website round-robin rotation state)
     * @param eligibleServers non-empty list of eligible backend servers
     * @return the selected BackendServer
     */
    BackendServer selectBackend(Long websiteId, List<BackendServer> eligibleServers);
}
