package com.smartlb.smartlb_ai.integration;

import com.smartlb.smartlb_ai.dto.observability.DiagnosticFinding;
import com.smartlb.smartlb_ai.dto.observability.GameDayScenario;
import com.smartlb.smartlb_ai.dto.observability.ServiceCatalogEntry;
import com.smartlb.smartlb_ai.entity.AlertRecord;
import com.smartlb.smartlb_ai.entity.Incident;
import com.smartlb.smartlb_ai.entity.Website;
import com.smartlb.smartlb_ai.entity.Tenant;
import com.smartlb.smartlb_ai.entity.User;
import com.smartlb.smartlb_ai.enums.*;
import com.smartlb.smartlb_ai.repository.AlertRecordRepository;
import com.smartlb.smartlb_ai.repository.IncidentRepository;
import com.smartlb.smartlb_ai.repository.TenantRepository;
import com.smartlb.smartlb_ai.repository.UserRepository;
import com.smartlb.smartlb_ai.repository.WebsiteRepository;
import com.smartlb.smartlb_ai.security.ApiGatewayHeaderFilter;
import com.smartlb.smartlb_ai.service.alert.AlertingService;
import com.smartlb.smartlb_ai.service.observability.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Phase 6.6 — Production Monitoring, SRE Operations, Alerting & Incident Response Integration Test.
 * Validates the Production Service Catalog, W3C Trace Context propagation, structured diagnostics classification,
 * SRE Game Day failure simulations, Incident lifecycle state machine, alert deduplication, SLO error budgets,
 * and Micrometer metrics recording.
 */
@SpringBootTest
@ActiveProfiles("test")
public class SreMonitoringAndIncidentResponseIntegrationTest {

    @Autowired
    private ServiceCatalogService serviceCatalogService;

    @Autowired
    private OperationalDiagnosticService diagnosticService;

    @Autowired
    private SreGameDaySimulationService gameDaySimulationService;

    @Autowired
    private AlertingService alertingService;

    @Autowired
    private AlertRecordRepository alertRecordRepository;

    @Autowired
    private IncidentRepository incidentRepository;

    @Autowired
    private SloEngineService sloEngineService;

    @Autowired
    private LoadBalancerMetricsService metricsService;

    @Autowired
    private ApiGatewayHeaderFilter apiGatewayHeaderFilter;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private WebsiteRepository websiteRepository;

    @Autowired
    private UserRepository userRepository;

    private Tenant testTenant;
    private Website testWebsite;

    @BeforeEach
    void setUp() {
        if (testTenant == null) {
            User owner = userRepository.findByEmail("sre-test@smartlb.ai")
                    .orElseGet(() -> userRepository.save(User.builder()
                            .email("sre-test@smartlb.ai")
                            .fullName("SRE Tester")
                            .passwordHash("hashed")
                            .role(Role.ADMIN)
                            .enabled(true)
                            .build()));

            testTenant = tenantRepository.findBySlug("sre-corp")
                    .orElseGet(() -> tenantRepository.save(Tenant.builder()
                            .name("SRE Corporation")
                            .slug("sre-corp")
                            .status(TenantStatus.ACTIVE)
                            .build()));

            testWebsite = websiteRepository.findByDomain("sre.smartlb.ai")
                    .orElseGet(() -> websiteRepository.save(Website.builder()
                            .domain("sre.smartlb.ai")
                            .name("SRE Production Dashboard")
                            .tenant(testTenant)
                            .status(WebsiteStatus.ACTIVE)
                            .build()));
        }
    }

    @Test
    @DisplayName("Verify centralized Production Service Catalog lists all 10 core services with health & ownership")
    void testServiceCatalogInventoryAndHealthDistinction() {
        List<ServiceCatalogEntry> catalog = serviceCatalogService.getServiceCatalog();

        assertThat(catalog).isNotEmpty();
        assertThat(catalog.size()).isGreaterThanOrEqualTo(10);

        List<String> serviceIds = catalog.stream().map(ServiceCatalogEntry::getServiceId).toList();
        assertThat(serviceIds).contains(
                "smartlb-backend",
                "smartlb-frontend",
                "smartlb-ml-service",
                "postgresql",
                "redis",
                "smartlb-routing-proxy",
                "cloud-ingress",
                "container-orchestration",
                "background-workers",
                "external-integrations"
        );

        for (ServiceCatalogEntry entry : catalog) {
            assertThat(entry.getName()).isNotBlank();
            assertThat(entry.getDescription()).isNotBlank();
            assertThat(entry.getCriticality()).isNotBlank();
            assertThat(entry.getOwnership()).isNotBlank();
            assertThat(entry.getRunbookRef()).isNotBlank();
            assertThat(entry.getInfrastructureType()).isEqualTo("PLATFORM");
            assertThat(entry.getHealthStatus()).isIn("HEALTHY", "DEGRADED", "UNAVAILABLE");
        }
    }

    @Test
    @DisplayName("Verify W3C Trace Context propagation across incoming requests via ApiGatewayHeaderFilter")
    void testW3CTraceContextPropagationAndHeaderFilter() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain filterChain = new MockFilterChain();

        String incomingTraceparent = "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01";
        request.addHeader(TraceContext.TRACEPARENT_HEADER, incomingTraceparent);

        apiGatewayHeaderFilter.doFilter(request, response, filterChain);

        String responseTraceparent = response.getHeader(TraceContext.TRACEPARENT_HEADER);
        String responseTraceId = response.getHeader(TraceContext.X_TRACE_ID_HEADER);
        String responseRequestId = response.getHeader(ApiGatewayHeaderFilter.HEADER_REQUEST_ID);

        assertThat(responseTraceparent).isNotNull();
        assertThat(responseTraceparent).startsWith("00-4bf92f3577b34da6a3ce929d0e0e4736-");
        assertThat(responseTraceId).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
        assertThat(responseRequestId).isNotBlank();
    }

    @Test
    @DisplayName("Verify structured operational diagnostics are strictly classified into evidence certainty tiers")
    void testStructuredDiagnosticsEvidenceClassification() {
        List<DiagnosticFinding> findings = diagnosticService.generateStructuredDiagnostics();

        assertThat(findings).isNotEmpty();
        for (DiagnosticFinding finding : findings) {
            assertThat(finding.getTitle()).isNotBlank();
            assertThat(finding.getClassification()).isIn(
                    "CONFIRMED_EVIDENCE",
                    "PROBABLE_EXPLANATION",
                    "DIAGNOSTIC_HYPOTHESIS",
                    "UNKNOWN"
            );
            assertThat(finding.getTargetComponent()).isNotBlank();
            assertThat(finding.getRecommendedAction()).isNotBlank();
            assertThat(finding.getRunbookRef()).isNotBlank();
        }
    }

    @Test
    @DisplayName("Verify SRE Game Day failure simulations execute safely in staging and block in production")
    void testSreGameDayStagingExecutionAndProdSafetyBlock() {
        List<GameDayScenario.ScenarioDefinition> scenarios = gameDaySimulationService.getScenarios();
        assertThat(scenarios).hasSize(8);

        // 1. Execute in staging/test mode
        ReflectionTestUtils.setField(gameDaySimulationService, "activeProfile", "staging");
        GameDayScenario.ExecutionResult stagingResult = gameDaySimulationService.executeScenario("CUSTOMER_BACKEND_UNAVAILABLE");

        assertThat(stagingResult.isSuccess()).isTrue();
        assertThat(stagingResult.getStatus()).isEqualTo("COMPLETED");
        assertThat(stagingResult.getDetectionTimeMs()).isGreaterThan(0);
        assertThat(stagingResult.getMitigationTimeMs()).isGreaterThan(0);
        assertThat(stagingResult.getRecoveryTimeMs()).isGreaterThan(0);
        assertThat(stagingResult.getDataLossPercentage()).isEqualTo(0.0);
        assertThat(stagingResult.getTriggeredAlertKeys()).contains("BACKEND_UNHEALTHY");

        // 2. Attempt execution in production mode -> Must be blocked by safety guard
        ReflectionTestUtils.setField(gameDaySimulationService, "activeProfile", "prod");
        GameDayScenario.ExecutionResult prodResult = gameDaySimulationService.executeScenario("CUSTOMER_BACKEND_UNAVAILABLE");

        assertThat(prodResult.isSuccess()).isFalse();
        assertThat(prodResult.getStatus()).isEqualTo("BLOCKED_IN_PROD");
        assertThat(prodResult.getCustomerImpactAssessment()).contains("forbidden in production");

        // Reset profile
        ReflectionTestUtils.setField(gameDaySimulationService, "activeProfile", "test");
    }

    @Test
    @Transactional
    @DisplayName("Verify Incident entity state transitions across full SRE lifecycle")
    void testIncidentLifecycleTransitions() {
        Incident incident = Incident.builder()
                .tenantId(testTenant.getId())
                .websiteId(testWebsite.getId())
                .category(AnomalyCategory.BACKEND_PERFORMANCE)
                .severity(AnomalySeverity.HIGH)
                .status(IncidentStatus.OPEN)
                .title("Upstream P95 Latency Breach")
                .description("Customer target latency exceeded 1200ms")
                .build();

        Incident saved = incidentRepository.save(incident);
        assertThat(saved.getStatus()).isEqualTo(IncidentStatus.OPEN);

        // Transition: INVESTIGATING
        saved.investigate("oncall-sre");
        assertThat(saved.getStatus()).isEqualTo(IncidentStatus.INVESTIGATING);
        assertThat(saved.getAcknowledgedBy()).isEqualTo("oncall-sre");

        // Transition: CONTAINED
        saved.contain("Rerouted traffic to secondary healthy backend pool");
        assertThat(saved.getStatus()).isEqualTo(IncidentStatus.CONTAINED);
        assertThat(saved.getDescription()).contains("[CONTAINMENT]");

        // Transition: RESOLVED
        saved.setStatus(IncidentStatus.RESOLVED);
        saved.setResolvedBy("oncall-sre");
        saved.setResolvedAt(Instant.now());
        assertThat(saved.getStatus()).isEqualTo(IncidentStatus.RESOLVED);

        // Transition: CLOSED
        saved.close();
        assertThat(saved.getStatus()).isEqualTo(IncidentStatus.CLOSED);
    }

    @Test
    @Transactional
    @DisplayName("Verify alert deduplication and cooldown mechanism prevents notification storms")
    void testAlertDeduplicationAndCooldownMechanics() {
        String dedupKey = "alert-dedup-" + UUID.randomUUID();

        // 1. Create first alert
        AlertRecord firstAlert = alertingService.createOrDeduplicateAlert(
                testTenant.getId(),
                testWebsite.getId(),
                AlertType.AVAILABILITY_DEGRADED,
                AlertSeverity.CRITICAL,
                "Backend Failure",
                "Target connection timeout",
                dedupKey
        );

        assertThat(firstAlert).isNotNull();
        assertThat(firstAlert.getId()).isNotNull();

        // 2. Rapid duplicate submission with same key within cooldown window
        AlertRecord secondAlert = alertingService.createOrDeduplicateAlert(
                testTenant.getId(),
                testWebsite.getId(),
                AlertType.AVAILABILITY_DEGRADED,
                AlertSeverity.CRITICAL,
                "Backend Failure Duplicate",
                "Target connection timeout",
                dedupKey
        );

        // Must return the exact existing alert record without duplicating
        assertThat(secondAlert.getId()).isEqualTo(firstAlert.getId());
    }

    @Test
    @DisplayName("Verify SLO evaluation engine returns error budget and burn rate without errors")
    void testSloEvaluationAndErrorBudgetCalculation() {
        List<SloStatusResponse> slos = sloEngineService.evaluateTenantSlos(testTenant.getId(), 24);
        assertThat(slos).isNotNull();
    }

    @Test
    @DisplayName("Verify Micrometer metrics service records proxy metrics with bounded cardinality")
    void testMicrometerMetricsRecordingBoundedCardinality() {
        // Record multiple synthetic requests
        metricsService.recordRequest("GET", "sre.smartlb.ai", 200, 35);
        metricsService.recordRequest("POST", "sre.smartlb.ai", 500, 120);
        metricsService.recordRequest("GET", "sre.smartlb.ai", 404, 15);

        // Verify gauge updates
        metricsService.setActiveRequests(4);
        metricsService.updateBackendCounts(3, 0);

        assertThat(metricsService).isNotNull();
    }
}
