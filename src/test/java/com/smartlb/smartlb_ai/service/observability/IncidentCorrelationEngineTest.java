package com.smartlb.smartlb_ai.service.observability;

import com.smartlb.smartlb_ai.entity.AlertRecord;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.enums.AlertSeverity;
import com.smartlb.smartlb_ai.enums.AlertStatus;
import com.smartlb.smartlb_ai.enums.AlertType;
import com.smartlb.smartlb_ai.enums.CircuitBreakerState;
import com.smartlb.smartlb_ai.enums.HealthStatus;
import com.smartlb.smartlb_ai.repository.AlertRecordRepository;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.service.state.BackendRuntimeState;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("IncidentCorrelationEngine Unit Tests")
class IncidentCorrelationEngineTest {

    @Mock private AlertRecordRepository alertRecordRepository;
    @Mock private BackendStateTracker backendStateTracker;
    @Mock private WebsiteRepository websiteRepository;
    @Mock private BackendServerRepository backendServerRepository;

    @InjectMocks
    private IncidentCorrelationEngine correlationEngine;

    @Test
    @DisplayName("Correlates latency spike and 504 timeouts into upstream saturation incident")
    void correlate_UpstreamSaturation() {
        Tenant tenant = Tenant.builder().id(10L).name("Acme").build();
        Website website = Website.builder().id(100L).tenant(tenant).domain("api.acme.com").build();

        AlertRecord alert = AlertRecord.builder()
            .id(1L)
            .tenantId(10L)
            .websiteId(100L)
            .alertType(AlertType.LATENCY_EXCEEDED)
            .severity(AlertSeverity.WARNING)
            .title("High latency observed")
            .message("504 Gateway Timeout and response latency exceeded 3000ms")
            .status(AlertStatus.OPEN)
            .createdAt(Instant.now())
            .build();

        when(alertRecordRepository.findByTenantIdAndStatusIn(eq(10L), any()))
            .thenReturn(List.of(alert));
        when(websiteRepository.findById(100L)).thenReturn(Optional.of(website));

        BackendServer server = BackendServer.builder().id(50L).name("Backend-1").host("10.0.1.5").port(8080).build();
        when(backendServerRepository.findByWebsiteId(100L)).thenReturn(List.of(server));

        BackendRuntimeState state = new BackendRuntimeState(50L, HealthStatus.HEALTHY);
        when(backendStateTracker.getOrCreate(server)).thenReturn(state);

        List<CorrelatedIncident> incidents = correlationEngine.correlateActiveSignals(10L);

        assertThat(incidents).hasSize(1);
        CorrelatedIncident inc = incidents.get(0);
        assertThat(inc.severity()).isEqualTo("HIGH");
        assertThat(inc.title()).contains("Upstream Saturation");
        assertThat(inc.rootCauseHypothesis()).contains("Upstream backend nodes are saturated");
        assertThat(inc.recommendedActions()).isNotEmpty();
    }
}
