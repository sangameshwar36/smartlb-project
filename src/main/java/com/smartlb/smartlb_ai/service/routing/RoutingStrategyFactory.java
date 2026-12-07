package com.smartlb.smartlb_ai.service.routing;

import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Factory and registry mapping RoutingStrategy enum values to their respective handlers.
 */
@Component
public class RoutingStrategyFactory {

    private final Map<RoutingStrategy, RoutingStrategyHandler> handlers = new EnumMap<>(RoutingStrategy.class);
    private final RoutingStrategyHandler defaultHandler;

    public RoutingStrategyFactory(List<RoutingStrategyHandler> handlerList) {
        RoutingStrategyHandler fallback = null;
        for (RoutingStrategyHandler handler : handlerList) {
            handlers.put(handler.getStrategy(), handler);
            if (handler.getStrategy() == RoutingStrategy.ROUND_ROBIN) {
                fallback = handler;
            }
        }
        this.defaultHandler = fallback != null ? fallback : handlerList.get(0);
    }

    public RoutingStrategyHandler getHandler(RoutingStrategy strategy) {
        if (strategy == null) {
            return defaultHandler;
        }
        return handlers.getOrDefault(strategy, defaultHandler);
    }
}
