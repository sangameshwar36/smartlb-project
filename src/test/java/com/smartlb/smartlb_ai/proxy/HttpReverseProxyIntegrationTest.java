package com.smartlb.smartlb_ai.proxy;

import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.RoutingPolicy;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.RoutingStrategy;
import com.smartlb.smartlb_ai.enums.TenantStatus;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.RoutingPolicyRepository;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import com.smartlb.smartlb_ai.service.telemetry.TelemetryCollectorService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisplayName("HTTP Reverse Proxy Full End-to-End Integration Tests")
class HttpReverseProxyIntegrationTest {

    @LocalServerPort
    private int port;

    private HttpClient client;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private WebsiteRepository websiteRepository;

    @Autowired
    private RoutingPolicyRepository routingPolicyRepository;

    @Autowired
    private BackendServerRepository backendServerRepository;

    @Autowired
    private BackendStateTracker backendStateTracker;

    @Autowired
    private TelemetryCollectorService telemetryCollectorService;

    @Autowired
    private TelemetryAggregateRepository telemetryAggregateRepository;

    private HttpServer serverA;
    private HttpServer serverB;
    private HttpServer serverC;

    private int portA;
    private int portB;
    private int portC;

    private final AtomicInteger countA = new AtomicInteger(0);
    private final AtomicInteger countB = new AtomicInteger(0);
    private final AtomicInteger countC = new AtomicInteger(0);

    private Tenant tenant;
    private Website website;
    private BackendServer backendA;
    private BackendServer backendB;
    private BackendServer backendC;
    private RoutingPolicy routingPolicy;

    @BeforeAll
    void startUpstreamBackends() throws Exception {
        client = HttpClient.newHttpClient();

        // Start Backend A
        serverA = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serverA.createContext("/", exchange -> {
            countA.incrementAndGet();
            byte[] body = exchange.getRequestBody().readAllBytes();
            String responseStr = "backend-A" + (body.length > 0 ? ":echo=" + new String(body, StandardCharsets.UTF_8) : "");
            exchange.getResponseHeaders().set("X-Backend-Id", "backend-A");
            exchange.sendResponseHeaders(200, responseStr.getBytes().length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseStr.getBytes(StandardCharsets.UTF_8));
            }
        });
        serverA.start();
        portA = serverA.getAddress().getPort();

        // Start Backend B
        serverB = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serverB.createContext("/", exchange -> {
            countB.incrementAndGet();
            byte[] body = exchange.getRequestBody().readAllBytes();
            String responseStr = "backend-B" + (body.length > 0 ? ":echo=" + new String(body, StandardCharsets.UTF_8) : "");
            exchange.getResponseHeaders().set("X-Backend-Id", "backend-B");
            exchange.sendResponseHeaders(200, responseStr.getBytes().length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseStr.getBytes(StandardCharsets.UTF_8));
            }
        });
        serverB.start();
        portB = serverB.getAddress().getPort();

        // Start Backend C
        serverC = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serverC.createContext("/", exchange -> {
            countC.incrementAndGet();
            byte[] body = exchange.getRequestBody().readAllBytes();
            String responseStr = "backend-C" + (body.length > 0 ? ":echo=" + new String(body, StandardCharsets.UTF_8) : "");
            exchange.getResponseHeaders().set("X-Backend-Id", "backend-C");
            exchange.sendResponseHeaders(200, responseStr.getBytes().length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseStr.getBytes(StandardCharsets.UTF_8));
            }
        });
        serverC.start();
        portC = serverC.getAddress().getPort();
    }

    @AfterAll
    void stopUpstreamBackends() {
        if (serverA != null) serverA.stop(0);
        if (serverB != null) serverB.stop(0);
        if (serverC != null) serverC.stop(0);
    }

    @BeforeEach
    void resetState() {
        countA.set(0);
        countB.set(0);
        countC.set(0);
        backendStateTracker.clear();

        backendServerRepository.deleteAll();
        routingPolicyRepository.deleteAll();
        websiteRepository.deleteAll();
        tenantRepository.deleteAll();

        tenant = tenantRepository.save(Tenant.builder()
            .name("Test Tenant")
            .slug("test-tenant")
            .status(TenantStatus.ACTIVE)
            .build());

        website = websiteRepository.save(Website.builder()
            .tenant(tenant)
            .name("Demo Website")
            .domain("app.example.com")
            .status(WebsiteStatus.ACTIVE)
            .build());

        routingPolicy = routingPolicyRepository.save(RoutingPolicy.builder()
            .website(website)
            .strategy(RoutingStrategy.ROUND_ROBIN)
            .enabled(true)
            .build());

        backendA = backendServerRepository.save(BackendServer.builder()
            .website(website)
            .name("backend-A")
            .host("127.0.0.1")
            .port(portA)
            .weight(1)
            .enabled(true)
            .healthStatus(HealthStatus.HEALTHY)
            .build());

        backendB = backendServerRepository.save(BackendServer.builder()
            .website(website)
            .name("backend-B")
            .host("127.0.0.1")
            .port(portB)
            .weight(2)
            .enabled(true)
            .healthStatus(HealthStatus.HEALTHY)
            .build());

        backendC = backendServerRepository.save(BackendServer.builder()
            .website(website)
            .name("backend-C")
            .host("127.0.0.1")
            .port(portC)
            .weight(3)
            .enabled(true)
            .healthStatus(HealthStatus.HEALTHY)
            .build());

        // Set healthy in state tracker
        backendStateTracker.setHealthStatus(backendA.getId(), HealthStatus.HEALTHY);
        backendStateTracker.setHealthStatus(backendB.getId(), HealthStatus.HEALTHY);
        backendStateTracker.setHealthStatus(backendC.getId(), HealthStatus.HEALTHY);
    }

    @Test
    @DisplayName("GET request forwards correctly and returns upstream response body and headers")
    void testGetForwarding() throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/proxy/api/users"))
            .header("X-SmartLB-Domain", "app.example.com")
            .GET()
            .build();

        HttpResponse<String> response = client.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).startsWith("backend-");
        assertThat(response.headers().firstValue("X-Backend-Id")).isPresent();
    }

    @Test
    @DisplayName("POST request preserves and forwards request body correctly")
    void testPostBodyForwarding() throws Exception {
        String json = "{\"user\":\"test\"}";
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/proxy/api/submit"))
            .header("X-SmartLB-Domain", "app.example.com")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json))
            .build();

        HttpResponse<String> response = client.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains(":echo=" + json);
    }

    @Test
    @DisplayName("Round Robin rotates traffic across all eligible backends")
    void testRoundRobinForwardingDistribution() throws Exception {
        routingPolicy.setStrategy(RoutingStrategy.ROUND_ROBIN);
        routingPolicyRepository.save(routingPolicy);

        for (int i = 0; i < 6; i++) {
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/proxy/test"))
                .header("X-SmartLB-Domain", "app.example.com")
                .GET()
                .build();
            HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
            assertThat(res.statusCode()).isEqualTo(200);
        }

        // Each backend receives exactly 2 requests in 6 round-robin requests
        assertThat(countA.get()).isEqualTo(2);
        assertThat(countB.get()).isEqualTo(2);
        assertThat(countC.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("Weighted Round Robin distributes requests according to weights (1:2:3)")
    void testWeightedRoundRobinForwardingDistribution() throws Exception {
        routingPolicy.setStrategy(RoutingStrategy.WEIGHTED_ROUND_ROBIN);
        routingPolicyRepository.save(routingPolicy);

        // Total weights: 1 + 2 + 3 = 6. Over 12 requests: A=2, B=4, C=6
        for (int i = 0; i < 12; i++) {
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/proxy/weighted"))
                .header("X-SmartLB-Domain", "app.example.com")
                .GET()
                .build();
            HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
            assertThat(res.statusCode()).isEqualTo(200);
        }

        assertThat(countA.get()).isEqualTo(2);
        assertThat(countB.get()).isEqualTo(4);
        assertThat(countC.get()).isEqualTo(6);
    }

    @Test
    @DisplayName("Disabled or unhealthy backends are excluded from routing")
    void testExclusionOfUnhealthyAndDisabledBackends() throws Exception {
        // Disable backend B
        backendB.setEnabled(false);
        backendServerRepository.save(backendB);

        // Mark backend C UNHEALTHY
        backendStateTracker.setHealthStatus(backendC.getId(), HealthStatus.UNHEALTHY);
        backendC.setHealthStatus(HealthStatus.UNHEALTHY);
        backendServerRepository.save(backendC);

        // All requests should route exclusively to backend A
        for (int i = 0; i < 3; i++) {
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/proxy/test"))
                .header("X-SmartLB-Domain", "app.example.com")
                .GET()
                .build();
            HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
            assertThat(res.statusCode()).isEqualTo(200);
            assertThat(res.body()).isEqualTo("backend-A");
        }

        assertThat(countA.get()).isEqualTo(3);
        assertThat(countB.get()).isEqualTo(0);
        assertThat(countC.get()).isEqualTo(0);
    }

    @Test
    @DisplayName("When all backends are unhealthy, proxy returns 503 Service Unavailable")
    void testAllBackendsUnhealthyReturns503() throws Exception {
        backendStateTracker.setHealthStatus(backendA.getId(), HealthStatus.UNHEALTHY);
        backendStateTracker.setHealthStatus(backendB.getId(), HealthStatus.UNHEALTHY);
        backendStateTracker.setHealthStatus(backendC.getId(), HealthStatus.UNHEALTHY);

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/proxy/test"))
            .header("X-SmartLB-Domain", "app.example.com")
            .GET()
            .build();

        HttpResponse<String> response = client.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(503);
        assertThat(response.body()).contains("SERVICE_UNAVAILABLE");
    }

    @Test
    @DisplayName("Request for unknown domain returns 404 Not Found")
    void testUnknownDomainReturns404() throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/proxy/test"))
            .header("X-SmartLB-Domain", "nonexistent.example.com")
            .GET()
            .build();

        HttpResponse<String> response = client.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(404);
    }

    @Test
    @DisplayName("Active in-flight request counter increments during request and releases on completion")
    void testActiveRequestCounterLifecycle() throws Exception {
        // Verify active request count is 0 before request
        assertThat(backendStateTracker.getActiveRequests(backendA.getId())).isEqualTo(0);

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/proxy/check-lifecycle"))
            .header("X-SmartLB-Domain", "app.example.com")
            .GET()
            .build();

        HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(res.statusCode()).isEqualTo(200);

        // Wait briefly for Tomcat's worker thread to exit executeForwarding and finally block
        for (int i = 0; i < 20; i++) {
            if (backendStateTracker.getActiveRequests(backendA.getId()) == 0 &&
                backendStateTracker.getActiveRequests(backendB.getId()) == 0 &&
                backendStateTracker.getActiveRequests(backendC.getId()) == 0) {
                break;
            }
            Thread.sleep(25);
        }

        // Counter must be released back to 0 in finally block
        assertThat(backendStateTracker.getActiveRequests(backendA.getId())).isEqualTo(0);
        assertThat(backendStateTracker.getActiveRequests(backendB.getId())).isEqualTo(0);
        assertThat(backendStateTracker.getActiveRequests(backendC.getId())).isEqualTo(0);
    }

    @Test
    @DisplayName("Proxy forwarding records real request telemetry that flushes to database")
    void testProxyRequestTelemetryCollected() throws Exception {
        telemetryAggregateRepository.deleteAll();
        telemetryCollectorService.flushAggregates(); // reset window start

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/proxy/telemetry-test"))
            .header("X-SmartLB-Domain", "app.example.com")
            .GET()
            .build();

        HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
        assertThat(res.statusCode()).isEqualTo(200);

        // Allow server-side thread to finish recording telemetry
        Thread.sleep(50);
        // Explicitly trigger flush of in-memory telemetry
        telemetryCollectorService.flushAggregates();

        List<TelemetryAggregate> aggregates = telemetryAggregateRepository.findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(
            tenant.getId(),
            java.time.Instant.now().minus(java.time.Duration.ofMinutes(5)),
            java.time.Instant.now().plus(java.time.Duration.ofMinutes(5))
        );

        assertThat(aggregates).isNotEmpty();
        TelemetryAggregate agg = aggregates.get(0);
        assertThat(agg.getTotalRequests()).isGreaterThanOrEqualTo(1);
        assertThat(agg.getSuccessfulRequests()).isGreaterThanOrEqualTo(1);
        assertThat(agg.getAvgLatencyMs()).isGreaterThanOrEqualTo(0.0);
    }

    @Test
    @DisplayName("Failed proxy request (503 all backends unhealthy) collects telemetry with error5xx count")
    void testFailedProxyRequestTelemetryCollected() throws Exception {
        telemetryAggregateRepository.deleteAll();
        telemetryCollectorService.flushAggregates(); // reset window start

        // Mark all backends UNHEALTHY
        backendStateTracker.setHealthStatus(backendA.getId(), HealthStatus.UNHEALTHY);
        backendStateTracker.setHealthStatus(backendB.getId(), HealthStatus.UNHEALTHY);
        backendStateTracker.setHealthStatus(backendC.getId(), HealthStatus.UNHEALTHY);

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/proxy/fail-test"))
            .header("X-SmartLB-Domain", "app.example.com")
            .GET()
            .build();

        HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
        assertThat(res.statusCode()).isEqualTo(503);

        // Explicitly trigger flush of in-memory telemetry
        telemetryCollectorService.flushAggregates();

        List<TelemetryAggregate> aggregates = telemetryAggregateRepository.findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(
            tenant.getId(),
            java.time.Instant.now().minus(java.time.Duration.ofMinutes(5)),
            java.time.Instant.now().plus(java.time.Duration.ofMinutes(5))
        );

        assertThat(aggregates).isNotEmpty();
        TelemetryAggregate agg = aggregates.get(0);
        assertThat(agg.getTotalRequests()).isGreaterThanOrEqualTo(1);
        assertThat(agg.getError5xxCount()).isGreaterThanOrEqualTo(1);
        assertThat(agg.getSuccessfulRequests()).isEqualTo(0);

        // Restore health for subsequent tests
        backendStateTracker.setHealthStatus(backendA.getId(), HealthStatus.HEALTHY);
        backendStateTracker.setHealthStatus(backendB.getId(), HealthStatus.HEALTHY);
        backendStateTracker.setHealthStatus(backendC.getId(), HealthStatus.HEALTHY);
    }

    @Test
    @DisplayName("Least Connections strategy routes to backend with lowest active request count")
    void testLeastConnectionsRoutingEndToEnd() throws Exception {
        routingPolicy.setStrategy(RoutingStrategy.LEAST_CONNECTIONS);
        routingPolicyRepository.save(routingPolicy);

        // Artificial active requests on backendA and backendB
        backendStateTracker.incrementActiveRequests(backendA.getId());
        backendStateTracker.incrementActiveRequests(backendA.getId()); // active = 2
        backendStateTracker.incrementActiveRequests(backendB.getId()); // active = 1
        // backendC has active = 0

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/proxy/lc-test"))
            .header("X-SmartLB-Domain", "app.example.com")
            .GET()
            .build();

        HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).isEqualTo("backend-C");

        // Clean up artificial active requests
        backendStateTracker.decrementActiveRequests(backendA.getId());
        backendStateTracker.decrementActiveRequests(backendA.getId());
        backendStateTracker.decrementActiveRequests(backendB.getId());
    }

    @Test
    @DisplayName("Intelligent strategy routes end-to-end to backend with lowest composite penalty score")
    void testIntelligentRoutingEndToEnd() throws Exception {
        routingPolicy.setStrategy(RoutingStrategy.INTELLIGENT);
        routingPolicyRepository.save(routingPolicy);

        // Record telemetry making backendA low latency (10ms), backendB high latency (300ms), backendC elevated errors
        for (int i = 0; i < 6; i++) {
            telemetryCollectorService.recordRequest(com.smartlb.smartlb_ai.service.telemetry.RequestTelemetryEvent.builder()
                .tenantId(tenant.getId())
                .websiteId(website.getId())
                .backendId(backendA.getId())
                .statusCode(200)
                .latencyMs(10)
                .success(true)
                .timestamp(java.time.Instant.now())
                .build());

            telemetryCollectorService.recordRequest(com.smartlb.smartlb_ai.service.telemetry.RequestTelemetryEvent.builder()
                .tenantId(tenant.getId())
                .websiteId(website.getId())
                .backendId(backendB.getId())
                .statusCode(200)
                .latencyMs(300)
                .success(true)
                .timestamp(java.time.Instant.now())
                .build());

            telemetryCollectorService.recordRequest(com.smartlb.smartlb_ai.service.telemetry.RequestTelemetryEvent.builder()
                .tenantId(tenant.getId())
                .websiteId(website.getId())
                .backendId(backendC.getId())
                .statusCode(500)
                .latencyMs(200)
                .success(false)
                .timestamp(java.time.Instant.now())
                .build());
        }

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/proxy/intelligent-test"))
            .header("X-SmartLB-Domain", "app.example.com")
            .GET()
            .build();

        HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).isEqualTo("backend-A");
        assertThat(res.headers().firstValue("X-SmartLB-Backend")).contains("backend-A");
    }

    private int unusedPort() throws Exception {
        try (java.net.ServerSocket socket = new java.net.ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private BackendServer addDeadBackend() throws Exception {
        BackendServer dead = backendServerRepository.save(BackendServer.builder()
            .website(website)
            .name("backend-dead")
            .host("127.0.0.1")
            .port(unusedPort())
            .weight(1)
            .enabled(true)
            .healthStatus(HealthStatus.HEALTHY)
            .build());
        // Health checks have not noticed yet: the balancer still thinks it is up.
        backendStateTracker.setHealthStatus(dead.getId(), HealthStatus.HEALTHY);
        return dead;
    }

    @Test
    @DisplayName("GET requests fail over to a healthy backend when the selected one is unreachable")
    void testFailoverWhenBackendUnreachable() throws Exception {
        addDeadBackend();

        for (int i = 0; i < 8; i++) {
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/proxy/failover"))
                .header("X-SmartLB-Domain", "app.example.com")
                .GET()
                .build();
            HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
            assertThat(res.statusCode()).isEqualTo(200);
            assertThat(res.body()).startsWith("backend-");
        }

        assertThat(countA.get() + countB.get() + countC.get()).isEqualTo(8);
    }

    @Test
    @DisplayName("POST body is replayed intact on the failover backend after connection refused")
    void testPostFailoverReplaysBody() throws Exception {
        addDeadBackend();
        String json = "{\"order\":42}";

        for (int i = 0; i < 4; i++) {
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/proxy/orders"))
                .header("X-SmartLB-Domain", "app.example.com")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
            HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
            assertThat(res.statusCode()).isEqualTo(200);
            assertThat(res.body()).contains(":echo=" + json);
        }

        // Each POST reached exactly one live backend: nothing was sent twice.
        assertThat(countA.get() + countB.get() + countC.get()).isEqualTo(4);
    }

    @Test
    @DisplayName("When the only backend is unreachable, the 502 explains why")
    void testUnreachableOnlyBackendReturnsDescriptive502() throws Exception {
        backendServerRepository.deleteAll();
        backendStateTracker.clear();
        addDeadBackend();

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/proxy/x"))
            .header("X-SmartLB-Domain", "app.example.com")
            .GET()
            .build();
        HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(res.statusCode()).isEqualTo(502);
        assertThat(res.body()).contains("connection refused").doesNotContain(": null");
    }
}
