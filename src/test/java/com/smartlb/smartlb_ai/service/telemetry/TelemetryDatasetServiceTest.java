package com.smartlb.smartlb_ai.service.telemetry;

import com.smartlb.smartlb_ai.dto.telemetry.TelemetryDatasetPoint;
import com.smartlb.smartlb_ai.entity.TelemetryAggregate;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("TelemetryDatasetService Unit Tests")
class TelemetryDatasetServiceTest {

    @Mock private TenantAccessValidator accessValidator;
    @Mock private TelemetryAggregateRepository aggregateRepository;

    private TelemetryDatasetService datasetService;

    private Tenant tenant;
    private Website website;

    @BeforeEach
    void setUp() {
        datasetService = new TelemetryDatasetService(accessValidator, aggregateRepository);
        tenant = Tenant.builder().id(10L).name("Acme").slug("acme").build();
        website = Website.builder().id(100L).tenant(tenant).name("Site").domain("site.com").build();
    }

    @Test
    @DisplayName("Extracts chronological dataset for website and verifies tenant access")
    void testExtractDataset() {
        when(accessValidator.verifyAndGetWebsite(10L, 100L)).thenReturn(website);

        Instant t1 = Instant.now().minusSeconds(120);
        Instant t2 = Instant.now().minusSeconds(60);

        TelemetryAggregate agg1 = TelemetryAggregate.builder()
            .tenantId(10L)
            .websiteId(100L)
            .backendId(1L)
            .windowStart(t1)
            .windowEnd(t1.plusSeconds(10))
            .totalRequests(100)
            .requestsPerSec(10.0)
            .avgLatencyMs(35.0)
            .error4xxCount(2)
            .error5xxCount(1)
            .build();

        TelemetryAggregate agg2 = TelemetryAggregate.builder()
            .tenantId(10L)
            .websiteId(100L)
            .backendId(2L)
            .windowStart(t1) // Same window, different backend
            .windowEnd(t1.plusSeconds(10))
            .totalRequests(50)
            .requestsPerSec(5.0)
            .avgLatencyMs(45.0)
            .error4xxCount(0)
            .error5xxCount(0)
            .build();

        TelemetryAggregate agg3 = TelemetryAggregate.builder()
            .tenantId(10L)
            .websiteId(100L)
            .backendId(1L)
            .windowStart(t2)
            .windowEnd(t2.plusSeconds(10))
            .totalRequests(200)
            .requestsPerSec(20.0)
            .avgLatencyMs(30.0)
            .error4xxCount(0)
            .error5xxCount(0)
            .build();

        when(aggregateRepository.findByTenantIdAndWebsiteIdAndWindowStartBetweenOrderByWindowStartAsc(
            eq(10L), eq(100L), any(), any()
        )).thenReturn(List.of(agg1, agg2, agg3));

        List<TelemetryDatasetPoint> dataset = datasetService.getWebsiteDataset(10L, 100L, 30);

        verify(accessValidator).verifyAndGetWebsite(10L, 100L);
        assertThat(dataset).hasSize(2); // Two aggregated time windows

        // Window t1 sums load from backend 1 and backend 2
        TelemetryDatasetPoint p1 = dataset.get(0);
        assertThat(p1.getTimestamp()).isEqualTo(t1);
        assertThat(p1.getTotalRequests()).isEqualTo(150L);
        assertThat(p1.getRequestsPerSec()).isEqualTo(15.0);
        // Error rate: 3 errors / 150 total = 2.0%
        assertThat(p1.getErrorRatePercent()).isEqualTo(2.0);

        // Window t2
        TelemetryDatasetPoint p2 = dataset.get(1);
        assertThat(p2.getTimestamp()).isEqualTo(t2);
        assertThat(p2.getTotalRequests()).isEqualTo(200L);
        assertThat(p2.getRequestsPerSec()).isEqualTo(20.0);
    }
}
