package com.smartlb.smartlb_ai.service.health;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.service.TargetSecurityValidator;
import com.smartlb.smartlb_ai.service.state.BackendRuntimeState;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Health Check Service Unit & Integration Tests")
class HealthCheckServiceTest {

    @Mock
    private BackendServerRepository backendServerRepository;

    @Mock
    private com.smartlb.smartlb_ai.repository.HealthTransitionEventRepository healthTransitionEventRepository;

    private SmartLbProperties properties;
    private BackendStateTracker stateTracker;
    private TargetSecurityValidator targetSecurityValidator;
    private HealthCheckService healthCheckService;

    private HttpServer mockServer;
    private int mockServerPort;
    private final AtomicInteger mockServerResponseCode = new AtomicInteger(200);

    @BeforeEach
    void setUp() throws Exception {
        properties = new SmartLbProperties();
        properties.getHealthCheck().setConnectTimeoutMs(1000);
        properties.getHealthCheck().setResponseTimeoutMs(1000);
        properties.getHealthCheck().setFailureThreshold(3);
        properties.getHealthCheck().setRecoveryThreshold(2);
        properties.getHealthCheck().setPath("/health");
        properties.getHealthCheck().setAllowPrivateTargets(true);

        stateTracker = new BackendStateTracker();
        targetSecurityValidator = new TargetSecurityValidator(properties);

        healthCheckService = new HealthCheckService(
            properties,
            backendServerRepository,
            stateTracker,
            targetSecurityValidator,
            healthTransitionEventRepository
        );
        healthCheckService.init();

        // Start controllable JDK HttpServer
        mockServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mockServer.createContext("/health", exchange -> {
            int code = mockServerResponseCode.get();
            byte[] response = (code == 200 ? "OK" : "ERROR").getBytes();
            exchange.sendResponseHeaders(code, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        });
        mockServer.start();
        mockServerPort = mockServer.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        if (mockServer != null) {
            mockServer.stop(0);
        }
    }

    @Test
    @DisplayName("Successful probe updates state and establishes health after recovery threshold")
    void testSuccessfulProbingAndRecovery() {
        BackendServer server = BackendServer.builder()
            .id(10L)
            .name("test-server")
            .host("127.0.0.1")
            .port(mockServerPort)
            .enabled(true)
            .healthStatus(HealthStatus.UNKNOWN)
            .build();

        when(backendServerRepository.findById(10L)).thenReturn(Optional.of(server));

        // 1st successful check (recovery threshold is 2)
        HealthCheckResult result1 = healthCheckService.probeServer(server);
        assertThat(result1.successful()).isTrue();
        assertThat(result1.statusCode()).isEqualTo(200);

        healthCheckService.handleProbeResult(server, result1);
        BackendRuntimeState state = stateTracker.getOrCreate(server);
        assertThat(state.getConsecutiveSuccesses().get()).isEqualTo(1);
        assertThat(state.getHealthStatus()).isEqualTo(HealthStatus.UNKNOWN); // not yet 2

        // 2nd successful check -> hits recovery threshold
        HealthCheckResult result2 = healthCheckService.probeServer(server);
        healthCheckService.handleProbeResult(server, result2);

        assertThat(state.getConsecutiveSuccesses().get()).isEqualTo(2);
        assertThat(state.getHealthStatus()).isEqualTo(HealthStatus.HEALTHY);
        verify(backendServerRepository, atLeastOnce()).save(any(BackendServer.class));
    }

    @Test
    @DisplayName("Failing probe transitions to UNHEALTHY after failure threshold is reached")
    void testFailureThresholdTransition() {
        BackendServer server = BackendServer.builder()
            .id(20L)
            .name("failing-server")
            .host("127.0.0.1")
            .port(mockServerPort)
            .enabled(true)
            .healthStatus(HealthStatus.HEALTHY)
            .build();

        when(backendServerRepository.findById(20L)).thenReturn(Optional.of(server));

        // Configure mock server to return 500 Internal Server Error
        mockServerResponseCode.set(500);

        // Probe 1 & 2: Consecutive failures increment, but still HEALTHY (threshold is 3)
        HealthCheckResult r1 = healthCheckService.probeServer(server);
        assertThat(r1.successful()).isFalse();
        healthCheckService.handleProbeResult(server, r1);

        HealthCheckResult r2 = healthCheckService.probeServer(server);
        healthCheckService.handleProbeResult(server, r2);

        BackendRuntimeState state = stateTracker.getOrCreate(server);
        assertThat(state.getConsecutiveFailures().get()).isEqualTo(2);
        assertThat(state.getHealthStatus()).isEqualTo(HealthStatus.HEALTHY);

        // Probe 3: Hits failure threshold -> transitions to UNHEALTHY
        HealthCheckResult r3 = healthCheckService.probeServer(server);
        healthCheckService.handleProbeResult(server, r3);

        assertThat(state.getConsecutiveFailures().get()).isEqualTo(3);
        assertThat(state.getHealthStatus()).isEqualTo(HealthStatus.UNHEALTHY);
        verify(backendServerRepository, atLeastOnce()).save(any(BackendServer.class));
    }

    @Test
    @DisplayName("SSRF destinations are blocked before network socket is created")
    void testSsrfDestinationBlocked() {
        BackendServer metadataServer = BackendServer.builder()
            .id(99L)
            .name("metadata-service")
            .host("169.254.169.254")
            .port(80)
            .enabled(true)
            .healthStatus(HealthStatus.UNKNOWN)
            .build();

        HealthCheckResult result = healthCheckService.probeServer(metadataServer);
        assertThat(result.successful()).isFalse();
        assertThat(result.errorMessage()).contains("SSRF");
    }
}
