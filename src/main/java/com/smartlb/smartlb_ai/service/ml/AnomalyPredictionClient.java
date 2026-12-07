package com.smartlb.smartlb_ai.service.ml;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.ml.AnomalyPredictionRequest;
import com.smartlb.smartlb_ai.dto.ml.AnomalyPredictionResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Optional;

/**
 * Bounded HTTP client communicating with Python ML service for unsupervised Isolation Forest anomaly scoring.
 * Gracefully falls back if service is offline, unreachable, or times out.
 */
@Component
public class AnomalyPredictionClient {

    private static final Logger log = LoggerFactory.getLogger(AnomalyPredictionClient.class);

    private final SmartLbProperties properties;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public AnomalyPredictionClient(SmartLbProperties properties) {
        this.properties = properties;
        int connectTimeout = Math.max(100, properties.getMl().getConnectTimeoutMs());
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(connectTimeout))
            .build();

        this.objectMapper = new ObjectMapper();
        this.objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    /**
     * Request an anomaly evaluation from the ML service.
     */
    public Optional<AnomalyPredictionResponse> predictAnomaly(AnomalyPredictionRequest request) {
        if (!properties.getMl().isEnabled() || request == null) {
            return Optional.empty();
        }

        String baseUrl = properties.getMl().getServiceUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return Optional.empty();
        }

        String url = baseUrl.replaceAll("/+$", "") + "/predict/anomaly";
        try {
            String requestJson = objectMapper.writeValueAsString(request);
            int readTimeout = Math.max(200, properties.getMl().getReadTimeoutMs());

            HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                .timeout(Duration.ofMillis(readTimeout))
                .build();

            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                AnomalyPredictionResponse pred = objectMapper.readValue(response.body(), AnomalyPredictionResponse.class);
                return Optional.of(pred);
            }

            log.warn("ML anomaly service returned HTTP {}: {}", response.statusCode(), response.body());
            return Optional.empty();

        } catch (HttpTimeoutException e) {
            log.warn("ML anomaly service timed out after {}ms", properties.getMl().getReadTimeoutMs());
            return Optional.empty();
        } catch (ConnectException e) {
            log.debug("ML anomaly service connection failed at {}: {}", url, e.getMessage());
            return Optional.empty();
        } catch (Exception e) {
            log.warn("Error calling ML anomaly service: {}", e.getMessage());
            return Optional.empty();
        }
    }
}
