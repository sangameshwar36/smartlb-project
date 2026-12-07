package com.smartlb.smartlb_ai.service.telemetry;

import com.smartlb.smartlb_ai.config.SmartLbProperties;
import com.smartlb.smartlb_ai.dto.monitoring.BackendServerMonitoringResponse;
import com.smartlb.smartlb_ai.dto.monitoring.HealthEventResponse;
import com.smartlb.smartlb_ai.dto.monitoring.MonitoringOverviewResponse;
import com.smartlb.smartlb_ai.dto.monitoring.TimeseriesDataPoint;
import com.smartlb.smartlb_ai.entity.*;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.enums.TenantStatus;
import com.smartlb.smartlb_ai.enums.WebsiteStatus;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.HealthTransitionEventRepository;
import com.smartlb.smartlb_ai.repository.TelemetryAggregateRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Monitoring Service Unit Tests")
class MonitoringServiceTest {

    @Mock
    private TenantAccessValidator tenantAccessValidator;

    @Mock
    private TelemetryAggregateRepository telemetryAggregateRepository;

    @Mock
    private HealthTransitionEventRepository healthTransitionEventRepository;

    @Mock
    private WebsiteRepository websiteRepository;

    @Mock
    private BackendServerRepository backendServerRepository;

    private SmartLbProperties properties;
    private BackendStateTracker stateTracker;
    private MonitoringService monitoringService;

    private Tenant tenant;
    private Website website;
    private BackendServer server;

    @BeforeEach
    void setUp() {
        properties = new SmartLbProperties();
        stateTracker = new BackendStateTracker();

        monitoringService = new MonitoringService(
            properties,
            tenantAccessValidator,
            telemetryAggregateRepository,
            healthTransitionEventRepository,
            websiteRepository,
            backendServerRepository,
            stateTracker
        );

        tenant = Tenant.builder().id(1L).name("Acme").slug("acme").status(TenantStatus.ACTIVE).build();
        website = Website.builder().id(10L).tenant(tenant).name("App").domain("app.acme.com").status(WebsiteStatus.ACTIVE).build();
        server = BackendServer.builder().id(100L).website(website).name("s1").host("127.0.0.1").port(8081).enabled(true).healthStatus(HealthStatus.HEALTHY).build();
    }

    @Test
    @DisplayName("Returns aggregated tenant overview metrics accurately")
    void testGetTenantOverview() {
        when(tenantAccessValidator.verifyAndGetTenant(1L)).thenReturn(tenant);

        TelemetryAggregate aggregate = TelemetryAggregate.builder()
            .tenantId(1L).websiteId(10L).backendId(100L)
            .windowStart(Instant.now().minusSeconds(60))
            .windowEnd(Instant.now())
            .totalRequests(100)
            .successfulRequests(95)
            .error4xxCount(3)
            .error5xxCount(2)
            .timeoutCount(1)
            .avgLatencyMs(45.5)
            .p50LatencyMs(30.0)
            .p95LatencyMs(85.0)
            .p99LatencyMs(110.0)
            .requestsPerSec(1.67)
            .build();

        when(telemetryAggregateRepository.findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(eq(1L), any(), any()))
            .thenReturn(List.of(aggregate));
        when(websiteRepository.findByTenant(tenant)).thenReturn(List.of(website));
        when(backendServerRepository.findByWebsite(website)).thenReturn(List.of(server));
        stateTracker.setHealthStatus(100L, HealthStatus.HEALTHY);

        MonitoringOverviewResponse overview = monitoringService.getTenantOverview(1L, 60);

        assertThat(overview.getTenantId()).isEqualTo(1L);
        assertThat(overview.getTotalRequests()).isEqualTo(100);
        assertThat(overview.getSuccessfulRequests()).isEqualTo(95);
        assertThat(overview.getError4xxCount()).isEqualTo(3);
        assertThat(overview.getError5xxCount()).isEqualTo(2);
        assertThat(overview.getSuccessPercentage()).isEqualTo(95.0);
        assertThat(overview.getErrorRatePercentage()).isEqualTo(5.0);
        assertThat(overview.getTotalWebsites()).isEqualTo(1);
        assertThat(overview.getTotalServers()).isEqualTo(1);
        assertThat(overview.getHealthyServers()).isEqualTo(1);
        assertThat(overview.getUnhealthyServers()).isEqualTo(0);
    }

    @Test
    @DisplayName("Returns grouped timeseries trend data")
    void testGetTimeseries() {
        when(tenantAccessValidator.verifyAndGetTenant(1L)).thenReturn(tenant);

        Instant ts = Instant.now().minusSeconds(30);
        TelemetryAggregate aggregate = TelemetryAggregate.builder()
            .tenantId(1L).websiteId(10L).backendId(100L)
            .windowStart(ts)
            .windowEnd(ts.plusSeconds(10))
            .totalRequests(50)
            .successfulRequests(48)
            .error4xxCount(2)
            .error5xxCount(0)
            .avgLatencyMs(25.0)
            .p95LatencyMs(40.0)
            .requestsPerSec(5.0)
            .build();

        when(telemetryAggregateRepository.findByTenantIdAndWindowStartBetweenOrderByWindowStartAsc(eq(1L), any(), any()))
            .thenReturn(List.of(aggregate));

        List<TimeseriesDataPoint> points = monitoringService.getTimeseries(1L, null, 60);

        assertThat(points).hasSize(1);
        assertThat(points.get(0).getTotalRequests()).isEqualTo(50);
        assertThat(points.get(0).getSuccessfulRequests()).isEqualTo(48);
        assertThat(points.get(0).getAvgLatencyMs()).isEqualTo(25.0);
    }

    @Test
    @DisplayName("Returns per-backend server monitoring status")
    void testGetWebsiteBackendMonitoring() {
        when(tenantAccessValidator.verifyAndGetWebsite(1L, 10L)).thenReturn(website);
        when(backendServerRepository.findByWebsite(website)).thenReturn(List.of(server));
        stateTracker.setHealthStatus(100L, HealthStatus.HEALTHY);
        stateTracker.incrementActiveRequests(100L);

        List<BackendServerMonitoringResponse> servers = monitoringService.getWebsiteBackendMonitoring(1L, 10L, 60);

        assertThat(servers).hasSize(1);
        assertThat(servers.get(0).getId()).isEqualTo(100L);
        assertThat(servers.get(0).getActiveRequests()).isEqualTo(1);
        assertThat(servers.get(0).getHealthStatus()).isEqualTo(HealthStatus.HEALTHY);
    }

    @Test
    @DisplayName("Returns health transition event audit history")
    void testGetHealthEvents() {
        when(tenantAccessValidator.verifyAndGetTenant(1L)).thenReturn(tenant);

        HealthTransitionEvent event = HealthTransitionEvent.builder()
            .id(1L).tenantId(1L).websiteId(10L).backendId(100L).backendName("s1")
            .previousStatus(HealthStatus.UNKNOWN)
            .newStatus(HealthStatus.HEALTHY)
            .reason("Active health probe threshold reached")
            .timestamp(Instant.now())
            .build();

        when(healthTransitionEventRepository.findByTenantIdOrderByTimestampDesc(eq(1L), any(Pageable.class)))
            .thenReturn(List.of(event));

        List<HealthEventResponse> events = monitoringService.getHealthEvents(1L, 10);

        assertThat(events).hasSize(1);
        assertThat(events.get(0).getNewStatus()).isEqualTo(HealthStatus.HEALTHY);
        assertThat(events.get(0).getBackendName()).isEqualTo("s1");
    }
}
