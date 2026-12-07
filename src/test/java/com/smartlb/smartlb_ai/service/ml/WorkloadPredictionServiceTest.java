package com.smartlb.smartlb_ai.service.ml;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionRequest;
import com.smartlb.smartlb_ai.dto.ml.WorkloadPredictionResponse;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("WorkloadPredictionService Unit Tests")
class WorkloadPredictionServiceTest {

    private SmartLbProperties properties;
    @Mock private WorkloadPredictionClient predictionClient;
    @Mock private TelemetryAggregateRepository telemetryAggregateRepository;
    @Mock private WebsiteRepository websiteRepository;

    private WorkloadPredictionService predictionService;

    private Tenant tenant;
    private Website website;

    @BeforeEach
    void setUp() {
        properties = new SmartLbProperties();
        properties.getMl().setEnabled(true);
        properties.getMl().setCacheTtlSeconds(30);

        predictionService = new WorkloadPredictionService(
            properties,
            predictionClient,
            telemetryAggregateRepository,
            websiteRepository
        );

        tenant = Tenant.builder().id(10L).name("Acme").slug("acme").build();
        website = Website.builder().id(100L).tenant(tenant).name("Site").domain("site.com").build();
    }

    @Test
    @DisplayName("Caches prediction and serves subsequent requests without re-invoking client")
    void testPredictionCaching() {
        when(websiteRepository.findById(100L)).thenReturn(Optional.of(website));

        WorkloadPredictionResponse response = WorkloadPredictionResponse.builder()
            .tenantId(10L)
            .websiteId(100L)
            .predictedRequestRate(18.5)
            .surgeDetected(false)
            .predictedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(60))
            .modelVersion("1.0.0")
            .build();

        when(predictionClient.predictWorkload(any(WorkloadPredictionRequest.class)))
            .thenReturn(Optional.of(response));

        // First call: calls client and caches
        Optional<WorkloadPredictionResponse> first = predictionService.getLatestPrediction(100L);
        assertThat(first).isPresent();
        assertThat(first.get().getPredictedRequestRate()).isEqualTo(18.5);

        // Second call: served from in-memory cache
        Optional<WorkloadPredictionResponse> second = predictionService.getLatestPrediction(100L);
        assertThat(second).isPresent();
        assertThat(second.get().getPredictedRequestRate()).isEqualTo(18.5);

        // Client was invoked only once!
        verify(predictionClient, times(1)).predictWorkload(any());
    }

    @Test
    @DisplayName("Returns empty Optional when ML service is unreachable without throwing errors")
    void testClientFailureFallback() {
        when(websiteRepository.findById(100L)).thenReturn(Optional.of(website));
        when(predictionClient.predictWorkload(any())).thenReturn(Optional.empty());

        Optional<WorkloadPredictionResponse> result = predictionService.getLatestPrediction(100L);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Returns empty Optional when ML feature is disabled by configuration")
    void testDisabledFeature() {
        properties.getMl().setEnabled(false);
        Optional<WorkloadPredictionResponse> result = predictionService.getLatestPrediction(100L);
        assertThat(result).isEmpty();
        verifyNoInteractions(predictionClient);
    }
}
