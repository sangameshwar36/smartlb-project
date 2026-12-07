package com.smartlb.smartlb_ai.service.capacity;

import com.smartlb.smartlb_ai.dto.capacity.CapacityForecastResponse;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.ForecastHorizon;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.OverloadRisk;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.ml.WorkloadPredictionService;
import com.smartlb.smartlb_ai.service.state.BackendRuntimeState;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("CapacityPlanningEngine Unit Tests")
class CapacityPlanningEngineTest {

    @Mock private BackendServerRepository backendServerRepository;
    @Mock private WebsiteRepository websiteRepository;
    @Mock private BackendStateTracker backendStateTracker;
    @Mock private TelemetryAggregateRepository telemetryRepository;
    @Mock private WorkloadPredictionService predictionService;

    @InjectMocks
    private CapacityPlanningEngine capacityPlanningEngine;

    private Website testWebsite;

    @BeforeEach
    void setUp() {
        testWebsite = new Website();
        testWebsite.setId(100L);
        testWebsite.setDomain("api.smartlb.local");
    }

    @Test
    @DisplayName("Generates multi-horizon forecast with healthy headroom")
    void generateForecast_HealthyHeadroom() {
        when(websiteRepository.findById(100L)).thenReturn(Optional.of(testWebsite));

        BackendServer b1 = BackendServer.builder()
            .id(1L)
            .host("backend-1.local")
            .port(8081)
            .enabled(true)
            .weight(100)
            .build();
        BackendServer b2 = BackendServer.builder()
            .id(2L)
            .host("backend-2.local")
            .port(8082)
            .enabled(true)
            .weight(100)
            .build();
        when(backendServerRepository.findByWebsiteId(100L)).thenReturn(List.of(b1, b2));

        BackendRuntimeState state1 = new BackendRuntimeState(1L, HealthStatus.HEALTHY);
        when(backendStateTracker.getOrCreate(any())).thenReturn(state1);

        CapacityForecastResponse response = capacityPlanningEngine.forecastCapacity(100L, ForecastHorizon.FIFTEEN_MINUTES);

        assertThat(response).isNotNull();
        assertThat(response.websiteId()).isEqualTo(100L);
        assertThat(response.websiteDomain()).isEqualTo("api.smartlb.local");
        assertThat(response.horizon()).isEqualTo(ForecastHorizon.FIFTEEN_MINUTES);
        assertThat(response.currentHealthyInstances()).isEqualTo(2);
        assertThat(response.measuredAvailableCapacityRps()).isGreaterThan(0.0);
        assertThat(response.capacityHeadroomPercent()).isGreaterThan(0.0);
        assertThat(response.overloadRisk()).isIn(OverloadRisk.LOW, OverloadRisk.MODERATE);
    }

    @Test
    @DisplayName("Detects critical overload risk when active instances are zero")
    void generateForecast_ZeroInstances() {
        when(websiteRepository.findById(100L)).thenReturn(Optional.of(testWebsite));
        when(backendServerRepository.findByWebsiteId(100L)).thenReturn(Collections.emptyList());

        CapacityForecastResponse response = capacityPlanningEngine.forecastCapacity(100L, ForecastHorizon.FIVE_MINUTES);

        assertThat(response.currentHealthyInstances()).isEqualTo(0);
        assertThat(response.measuredAvailableCapacityRps()).isEqualTo(0.0);
        assertThat(response.capacityHeadroomPercent()).isLessThanOrEqualTo(0.0);
        assertThat(response.overloadRisk()).isEqualTo(OverloadRisk.CRITICAL);
        assertThat(response.analysisNotes()).isNotEmpty();
    }
}
