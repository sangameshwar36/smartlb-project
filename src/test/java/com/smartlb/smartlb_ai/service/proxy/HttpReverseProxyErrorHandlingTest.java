package com.smartlb.smartlb_ai.service.proxy;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.exception.BadGatewayException;
import com.smartlb.smartlb_ai.exception.GatewayTimeoutException;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.RoutingPolicyRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.routing.BackendEligibilityEvaluator;
import com.smartlb.smartlb_ai.service.routing.RoutingStrategyFactory;
import com.smartlb.smartlb_ai.service.routing.RoutingStrategyHandler;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import com.smartlb.smartlb_ai.service.telemetry.TelemetryCollectorService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("HttpReverseProxyService Error Translation & Counter Release Tests")
class HttpReverseProxyErrorHandlingTest {

    @Mock private WebsiteRepository websiteRepository;
    @Mock private RoutingPolicyRepository routingPolicyRepository;
    @Mock private BackendServerRepository backendServerRepository;
    @Mock private BackendEligibilityEvaluator backendEligibilityEvaluator;
    @Mock private RoutingStrategyFactory routingStrategyFactory;
    @Mock private RoutingStrategyHandler routingStrategyHandler;
    @Mock private TelemetryCollectorService telemetryCollectorService;
    @Mock private HttpServletRequest request;
    @Mock private HttpServletResponse response;

    private BackendStateTracker backendStateTracker;
    private HttpReverseProxyService proxyService;
    private Website website;
    private BackendServer backend;

    @BeforeEach
    void setUp() {
        backendStateTracker = new BackendStateTracker();
        SmartLbProperties properties = new SmartLbProperties();
        properties.getProxy().setConnectTimeoutMs(100);
        properties.getProxy().setRequestTimeoutMs(100);

        proxyService = new HttpReverseProxyService(
                properties,
                websiteRepository,
                routingPolicyRepository,
                backendServerRepository,
                backendEligibilityEvaluator,
                routingStrategyFactory,
                backendStateTracker,
                telemetryCollectorService
        );
        proxyService.init();

        Tenant tenant = Tenant.builder().id(10L).name("Test Tenant").build();
        website = Website.builder()
                .id(1L)
                .tenant(tenant)
                .domain("app.example.com")
                .status(WebsiteStatus.ACTIVE)
                .build();

        backend = BackendServer.builder()
                .id(501L)
                .website(website)
                .name("backend-501")
                // Use a non-routable blackhole IP or closed port to induce failure
                .host("127.0.0.1")
                .port(64999) // Closed port
                .enabled(true)
                .weight(1)
                .healthStatus(HealthStatus.HEALTHY)
                .build();

        backendStateTracker.getOrCreate(backend);
        lenient().when(request.getHeader(anyString())).thenReturn(null);
        lenient().when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        lenient().when(request.getScheme()).thenReturn("http");
    }

    @Test
    @DisplayName("Upstream connection failure throws BadGatewayException (502) and releases active counter")
    void testConnectionFailureThrowsBadGatewayAndDecrementsCounter() {
        when(request.getHeader("X-SmartLB-Domain")).thenReturn("app.example.com");
        when(request.getMethod()).thenReturn("GET");
        when(websiteRepository.findByDomain("app.example.com")).thenReturn(Optional.of(website));
        when(routingPolicyRepository.findByWebsite(website)).thenReturn(Optional.empty());
        when(backendServerRepository.findByWebsiteAndEnabledTrue(website)).thenReturn(List.of(backend));
        when(backendEligibilityEvaluator.filterEligibleServers(List.of(backend))).thenReturn(List.of(backend));
        when(routingStrategyFactory.getHandler(RoutingStrategy.ROUND_ROBIN)).thenReturn(routingStrategyHandler);
        when(routingStrategyHandler.selectBackend(website.getId(), List.of(backend))).thenReturn(backend);

        assertThat(backendStateTracker.getActiveRequests(501L)).isEqualTo(0);

        assertThatThrownBy(() -> proxyService.forwardRequest(request, response, "/api/data"))
                .isInstanceOf(BadGatewayException.class);

        // Counter must be released in finally block even on connection failure
        assertThat(backendStateTracker.getActiveRequests(501L)).isEqualTo(0);

        // Verify failure telemetry was reported
        verify(telemetryCollectorService, times(1)).recordRequest(any());
    }

    @Test
    @DisplayName("Upstream timeout throws GatewayTimeoutException (504) and releases active counter")
    void testTimeoutThrowsGatewayTimeoutAndDecrementsCounter() throws Exception {
        com.sun.net.httpserver.HttpServer timeoutServer = com.sun.net.httpserver.HttpServer.create(
                new java.net.InetSocketAddress("127.0.0.1", 0), 0
        );
        timeoutServer.createContext("/slow", exchange -> {
            try {
                Thread.sleep(800);
                exchange.sendResponseHeaders(200, 0);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        timeoutServer.start();

        int timeoutPort = timeoutServer.getAddress().getPort();
        BackendServer slowBackend = BackendServer.builder()
                .id(502L)
                .website(website)
                .name("slow-backend")
                .host("127.0.0.1")
                .port(timeoutPort)
                .enabled(true)
                .weight(1)
                .healthStatus(HealthStatus.HEALTHY)
                .build();
        backendStateTracker.getOrCreate(slowBackend);

        try {
            when(request.getHeader("X-SmartLB-Domain")).thenReturn("app.example.com");
            when(request.getMethod()).thenReturn("GET");
            when(websiteRepository.findByDomain("app.example.com")).thenReturn(Optional.of(website));
            when(routingPolicyRepository.findByWebsite(website)).thenReturn(Optional.empty());
            when(backendServerRepository.findByWebsiteAndEnabledTrue(website)).thenReturn(List.of(slowBackend));
            when(backendEligibilityEvaluator.filterEligibleServers(List.of(slowBackend))).thenReturn(List.of(slowBackend));
            when(routingStrategyFactory.getHandler(RoutingStrategy.ROUND_ROBIN)).thenReturn(routingStrategyHandler);
            when(routingStrategyHandler.selectBackend(website.getId(), List.of(slowBackend))).thenReturn(slowBackend);

            assertThatThrownBy(() -> proxyService.forwardRequest(request, response, "/slow"))
                    .isInstanceOf(GatewayTimeoutException.class);

            // Counter must be decremented back to 0
            assertThat(backendStateTracker.getActiveRequests(502L)).isEqualTo(0);

            // Verify timeout telemetry was captured
            verify(telemetryCollectorService, atLeastOnce()).recordRequest(argThat(event ->
                    event != null && event.isTimeout() && event.getStatusCode() == 504
            ));
        } finally {
            timeoutServer.stop(0);
        }
    }
}
