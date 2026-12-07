package com.smartlb.smartlb_ai.service.routing;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.service.TargetSecurityValidator;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Backend Eligibility Evaluator Unit Tests")
class BackendEligibilityEvaluatorTest {

    private BackendEligibilityEvaluator evaluator;
    private BackendStateTracker stateTracker;
    private TargetSecurityValidator securityValidator;
    private SmartLbProperties properties;

    private BackendServer healthyEnabledServer;
    private BackendServer disabledServer;
    private BackendServer unknownServer;
    private BackendServer unhealthyServer;
    private BackendServer ssrfServer;

    @BeforeEach
    void setUp() {
        properties = new SmartLbProperties();
        properties.getProxy().setAllowPrivateTargets(true);
        securityValidator = new TargetSecurityValidator(properties);
        stateTracker = new BackendStateTracker();
        evaluator = new BackendEligibilityEvaluator(stateTracker, securityValidator);

        healthyEnabledServer = BackendServer.builder()
            .id(1L).name("healthy-server").host("127.0.0.1").port(8081).enabled(true).healthStatus(HealthStatus.HEALTHY).build();

        disabledServer = BackendServer.builder()
            .id(2L).name("disabled-server").host("127.0.0.1").port(8082).enabled(false).healthStatus(HealthStatus.HEALTHY).build();

        unknownServer = BackendServer.builder()
            .id(3L).name("unknown-server").host("127.0.0.1").port(8083).enabled(true).healthStatus(HealthStatus.UNKNOWN).build();

        unhealthyServer = BackendServer.builder()
            .id(4L).name("unhealthy-server").host("127.0.0.1").port(8084).enabled(true).healthStatus(HealthStatus.UNHEALTHY).build();

        ssrfServer = BackendServer.builder()
            .id(5L).name("metadata-server").host("169.254.169.254").port(80).enabled(true).healthStatus(HealthStatus.HEALTHY).build();

        // Seed state tracker
        stateTracker.setHealthStatus(1L, HealthStatus.HEALTHY);
        stateTracker.setHealthStatus(2L, HealthStatus.HEALTHY);
        stateTracker.setHealthStatus(3L, HealthStatus.UNKNOWN);
        stateTracker.setHealthStatus(4L, HealthStatus.UNHEALTHY);
        stateTracker.setHealthStatus(5L, HealthStatus.HEALTHY);
    }

    @Test
    @DisplayName("Only enabled and healthy servers passing security checks are eligible")
    void testEligibilityFiltering() {
        List<BackendServer> candidates = List.of(
            healthyEnabledServer,
            disabledServer,
            unknownServer,
            unhealthyServer,
            ssrfServer
        );

        List<BackendServer> eligible = evaluator.filterEligibleServers(candidates);

        assertThat(eligible).hasSize(1);
        assertThat(eligible.get(0).getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("Empty or null candidate list returns empty list")
    void testEmptyCandidates() {
        assertThat(evaluator.filterEligibleServers(null)).isEmpty();
        assertThat(evaluator.filterEligibleServers(List.of())).isEmpty();
    }
}
