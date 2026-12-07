package com.smartlb.smartlb_ai.service.routing;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.CircuitBreakerState;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.service.TargetSecurityValidator;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Evaluates backend server eligibility based on administrative enablement,
 * runtime health status, circuit-breaker states, and destination security rules.
 */
@Component
public class BackendEligibilityEvaluator {

    private static final Logger log = LoggerFactory.getLogger(BackendEligibilityEvaluator.class);

    private final SmartLbProperties properties;
    private final BackendStateTracker backendStateTracker;
    private final TargetSecurityValidator targetSecurityValidator;

    public BackendEligibilityEvaluator(
        BackendStateTracker backendStateTracker,
        TargetSecurityValidator targetSecurityValidator
    ) {
        this(new SmartLbProperties(), backendStateTracker, targetSecurityValidator);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public BackendEligibilityEvaluator(
        SmartLbProperties properties,
        BackendStateTracker backendStateTracker,
        TargetSecurityValidator targetSecurityValidator
    ) {
        this.properties = properties != null ? properties : new SmartLbProperties();
        this.backendStateTracker = backendStateTracker;
        this.targetSecurityValidator = targetSecurityValidator;
    }

    /**
     * Filters candidate servers to retain only eligible servers.
     * A server is eligible ONLY IF:
     * 1. Enabled administratively (enabled == true)
     * 2. Runtime health is HEALTHY (excludes UNKNOWN and UNHEALTHY)
     * 3. Circuit breaker allows routing (CLOSED or permitted probe in HALF_OPEN)
     * 4. Target host and port pass SSRF and security checks
     */
    public List<BackendServer> filterEligibleServers(List<BackendServer> servers) {
        if (servers == null || servers.isEmpty()) {
            return List.of();
        }

        List<BackendServer> eligible = new ArrayList<>();
        int halfOpenLimit = properties.getCircuitBreaker().getHalfOpenProbeLimit();
        boolean cbEnabled = properties.getCircuitBreaker().isEnabled();

        for (BackendServer server : servers) {
            if (!server.isEnabled()) {
                log.debug("Excluding backend {} (id={}): administratively disabled", server.getName(), server.getId());
                continue;
            }

            HealthStatus runtimeHealth = backendStateTracker.getRuntimeHealth(server);
            if (runtimeHealth != HealthStatus.HEALTHY) {
                log.debug("Excluding backend {} (id={}): health status is {}", server.getName(), server.getId(), runtimeHealth);
                continue;
            }

            if (cbEnabled && !backendStateTracker.isCircuitBreakerEligible(server, halfOpenLimit)) {
                CircuitBreakerState cbState = backendStateTracker.getCircuitBreakerState(server);
                log.warn("Excluding backend {} (id={}): circuit breaker is {}", server.getName(), server.getId(), cbState);
                continue;
            }

            if (!targetSecurityValidator.isProxyTargetAllowed(server.getHost(), server.getPort())) {
                log.warn("Excluding backend {} (id={}): blocked by proxy security validator ({}:{})",
                    server.getName(), server.getId(), server.getHost(), server.getPort());
                continue;
            }

            eligible.add(server);
        }

        return eligible;
    }
}
