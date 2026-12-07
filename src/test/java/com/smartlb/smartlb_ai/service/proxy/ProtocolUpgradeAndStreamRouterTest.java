package com.smartlb.smartlb_ai.service.proxy;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.service.observability.TraceContext;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.ProtocolType;
import com.smartlb.smartlb_ai.exception.BadGatewayException;
import com.smartlb.smartlb_ai.service.TargetSecurityValidator;
import com.smartlb.smartlb_ai.service.observability.LoadBalancerMetricsService;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Phase 7.3 — Protocol Upgrade & Stream Router Tests")
class ProtocolUpgradeAndStreamRouterTest {

    @Mock
    private TargetSecurityValidator targetSecurityValidator;

    private BackendStateTracker backendStateTracker;
    private LoadBalancerMetricsService metricsService;
    private SmartLbProperties properties;
    private ProtocolUpgradeAndStreamRouter router;

    private HttpServer mockSseServer;
    private int mockSsePort;

    @BeforeEach
    void setUp() throws Exception {
        backendStateTracker = new BackendStateTracker();
        metricsService = new LoadBalancerMetricsService(null);
        properties = new SmartLbProperties();
        properties.getProxy().setConnectTimeoutMs(2000);

        router = new ProtocolUpgradeAndStreamRouter(
            targetSecurityValidator,
            backendStateTracker,
            metricsService,
            properties
        );

        // Start mock SSE server
        mockSseServer = HttpServer.create(new InetSocketAddress(0), 0);
        mockSsePort = mockSseServer.getAddress().getPort();
        mockSseServer.createContext("/stream", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write("data: token-1\n\n".getBytes());
                os.flush();
                os.write("data: token-2\n\n".getBytes());
                os.flush();
            }
        });
        mockSseServer.start();
    }

    @AfterEach
    void tearDown() {
        if (mockSseServer != null) {
            mockSseServer.stop(0);
        }
    }

    @Test
    @DisplayName("Should detect protocols correctly from HTTP headers")
    void testDetectProtocols() {
        MockHttpServletRequest wsReq = new MockHttpServletRequest();
        wsReq.addHeader("Upgrade", "websocket");
        wsReq.addHeader("Connection", "Upgrade");
        assertThat(router.detectProtocol(wsReq)).isEqualTo(ProtocolType.WEBSOCKET);

        MockHttpServletRequest sseReq = new MockHttpServletRequest();
        sseReq.addHeader("Accept", "text/event-stream");
        assertThat(router.detectProtocol(sseReq)).isEqualTo(ProtocolType.SSE);

        MockHttpServletRequest grpcReq = new MockHttpServletRequest();
        grpcReq.setContentType("application/grpc+proto");
        assertThat(router.detectProtocol(grpcReq)).isEqualTo(ProtocolType.GRPC_HTTP2);

        MockHttpServletRequest plainReq = new MockHttpServletRequest();
        plainReq.addHeader("Accept", "application/json");
        assertThat(router.detectProtocol(plainReq)).isEqualTo(ProtocolType.HTTP_1_1);
    }

    @Test
    @DisplayName("Should enforce sticky affinity for WebSockets pinning client IP to backend")
    void testStickyWebSocketBackendAffinity() {
        Website website = Website.builder().id(100L).domain("chat.example.com").build();
        BackendServer b1 = BackendServer.builder().id(1L).name("b1").host("10.0.0.1").port(8080).build();
        BackendServer b2 = BackendServer.builder().id(2L).name("b2").host("10.0.0.2").port(8080).build();
        List<BackendServer> servers = List.of(b1, b2);

        BackendServer pinned1 = router.selectStickyWebSocketBackend(website, servers, "192.168.1.50");
        BackendServer pinned2 = router.selectStickyWebSocketBackend(website, servers, "192.168.1.50");

        assertThat(pinned1).isNotNull();
        assertThat(pinned2.getId()).isEqualTo(pinned1.getId());
    }

    @Test
    @DisplayName("Should stream Server-Sent Events with zero buffering and track active stream count")
    void testSseStreamingZeroBuffering() throws Exception {
        when(targetSecurityValidator.isTargetAllowed(anyString(), anyInt())).thenReturn(true);

        Website website = Website.builder()
            .id(100L)
            .domain("ai.example.com")
            .allowSseStreaming(true)
            .streamIdleTimeoutSeconds(10)
            .build();

        BackendServer server = BackendServer.builder()
            .id(50L)
            .name("sse-node")
            .host("127.0.0.1")
            .port(mockSsePort)
            .build();

        backendStateTracker.getOrCreate(server.getId(), HealthStatus.HEALTHY);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/stream");
        request.addHeader("Accept", "text/event-stream");
        MockHttpServletResponse response = new MockHttpServletResponse();

        TraceContext traceContext = TraceContext.fromTraceparentOrNew(null);

        router.streamSse(request, response, server, "/stream", website, traceContext);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).contains("text/event-stream");
        assertThat(response.getHeader("X-SmartLB-Protocol")).isEqualTo("SSE");
        assertThat(response.getContentAsString()).contains("data: token-1");
        assertThat(response.getContentAsString()).contains("data: token-2");

        // After completion, stream count decremented back to 0
        assertThat(backendStateTracker.getActiveStreamingConnections(server.getId())).isEqualTo(0);
    }

    @Test
    @DisplayName("Should reject streaming when protocol disabled in website settings")
    void testProtocolDisabledRejection() throws Exception {
        Website website = Website.builder()
            .id(100L)
            .domain("locked.example.com")
            .allowSseStreaming(false)
            .allowWebSockets(false)
            .build();

        BackendServer server = BackendServer.builder().id(1L).host("127.0.0.1").port(8080).build();

        MockHttpServletRequest sseReq = new MockHttpServletRequest("GET", "/events");
        MockHttpServletResponse sseRes = new MockHttpServletResponse();
        router.streamSse(sseReq, sseRes, server, "/events", website, null);
        assertThat(sseRes.getStatus()).isEqualTo(403);

        MockHttpServletRequest wsReq = new MockHttpServletRequest("GET", "/ws");
        wsReq.addHeader("Upgrade", "websocket");
        MockHttpServletResponse wsRes = new MockHttpServletResponse();
        router.relayWebSocket(wsReq, wsRes, server, "/ws", website, null);
        assertThat(wsRes.getStatus()).isEqualTo(426);
    }

    @Test
    @DisplayName("Should enforce TargetSecurityValidator SSRF check before connection upgrade")
    void testSsrfRejectionPriorToUpgrade() {
        when(targetSecurityValidator.isTargetAllowed("169.254.169.254", 80)).thenReturn(false);

        Website website = Website.builder().id(100L).allowWebSockets(true).allowSseStreaming(true).build();
        BackendServer metadataServer = BackendServer.builder().id(999L).host("169.254.169.254").port(80).build();

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> router.streamSse(request, response, metadataServer, "/meta", website, null))
            .isInstanceOf(BadGatewayException.class)
            .hasMessageContaining("SSRF");
    }
}
