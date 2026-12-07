package com.smartlb.smartlb_ai.service.ml;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionRequest;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionResponse;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("WorkloadPredictionClient Unit Tests")
class WorkloadPredictionClientTest {

    private HttpServer mockServer;
    private int mockPort;
    private SmartLbProperties properties;
    private WorkloadPredictionClient client;

    @BeforeEach
    void setUp() throws Exception {
        mockServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mockPort = mockServer.getAddress().getPort();
        mockServer.start();

        properties = new SmartLbProperties();
        properties.getMl().setEnabled(true);
        properties.getMl().setServiceUrl("http://127.0.0.1:" + mockPort);
        properties.getMl().setConnectTimeoutMs(500);
        properties.getMl().setReadTimeoutMs(800);

        client = new WorkloadPredictionClient(properties);
    }

    @AfterEach
    void tearDown() {
        if (mockServer != null) {
            mockServer.stop(0);
        }
    }

    @Test
    @DisplayName("Successfully parses valid JSON response from prediction service")
    void testSuccessfulPrediction() {
        String jsonResponse = """
            {
              "tenantId": 10,
              "websiteId": 100,
              "predictedRequestRate": 24.5,
              "confidenceLower": 21.0,
              "confidenceUpper": 28.0,
              "surgeDetected": true,
              "predictedAt": "2026-10-14T18:00:00Z",
              "expiresAt": "2026-10-14T18:01:00Z",
              "modelVersion": "1.0.0"
            }
            """;

        mockServer.createContext("/predict/workload", exchange -> {
            byte[] bytes = jsonResponse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        WorkloadPredictionRequest request = WorkloadPredictionRequest.builder()
            .tenantId(10L)
            .websiteId(100L)
            .recentRequestRates(List.of(10.0, 15.0, 20.0))
            .hourOfDay(14)
            .dayOfWeek(2)
            .build();

        Optional<WorkloadPredictionResponse> response = client.predictWorkload(request);

        assertThat(response).isPresent();
        WorkloadPredictionResponse pred = response.get();
        assertThat(pred.getTenantId()).isEqualTo(10L);
        assertThat(pred.getWebsiteId()).isEqualTo(100L);
        assertThat(pred.getPredictedRequestRate()).isEqualTo(24.5);
        assertThat(pred.getSurgeDetected()).isTrue();
        assertThat(pred.getModelVersion()).isEqualTo("1.0.0");
    }

    @Test
    @DisplayName("Handles HTTP 500 error gracefully by returning empty Optional")
    void testServerError() {
        mockServer.createContext("/predict/workload", exchange -> {
            byte[] bytes = "Internal Server Error".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        WorkloadPredictionRequest request = WorkloadPredictionRequest.builder()
            .tenantId(10L)
            .websiteId(100L)
            .recentRequestRates(List.of(10.0))
            .build();

        Optional<WorkloadPredictionResponse> response = client.predictWorkload(request);
        assertThat(response).isEmpty();
    }

    @Test
    @DisplayName("Handles timeout gracefully when prediction service is slow")
    void testTimeoutHandling() {
        mockServer.createContext("/predict/workload", exchange -> {
            try {
                Thread.sleep(1500); // Exceeds readTimeoutMs of 800ms
            } catch (InterruptedException ignored) {}
            byte[] bytes = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        WorkloadPredictionRequest request = WorkloadPredictionRequest.builder()
            .tenantId(10L)
            .websiteId(100L)
            .recentRequestRates(List.of(10.0))
            .build();

        Optional<WorkloadPredictionResponse> response = client.predictWorkload(request);
        assertThat(response).isEmpty();
    }

    @Test
    @DisplayName("Health check returns true when /health returns 200")
    void testHealthCheck() {
        mockServer.createContext("/health", exchange -> {
            byte[] bytes = "{\"status\":\"UP\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        assertThat(client.isServiceHealthy()).isTrue();
    }
}
