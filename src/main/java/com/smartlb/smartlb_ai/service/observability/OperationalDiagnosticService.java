package com.smartlb.smartlb_ai.service.observability;

import com.smartlb.smartlb_ai.dto.observability.DiagnosticFinding;
import com.smartlb.smartlb_ai.entity.BackendServer;
import com.smartlb.smartlb_ai.enums.AlertStatus;
import com.smartlb.smartlb_ai.repository.AlertRecordRepository;
import com.smartlb.smartlb_ai.repository.BackendServerRepository;
import com.smartlb.smartlb_ai.repository.IncidentRepository;
import com.smartlb.smartlb_ai.service.state.BackendRuntimeState;
import com.smartlb.smartlb_ai.service.state.BackendStateTracker;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.ThreadMXBean;
import java.util.*;

/**
 * Service that collects real JVM, database connection pool, backend fleet,
 * and operational telemetry metrics for SRE dashboards and automated diagnosis.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OperationalDiagnosticService {

    private final BackendServerRepository backendServerRepository;
    private final BackendStateTracker backendStateTracker;
    private final AlertRecordRepository alertRecordRepository;
    private final IncidentRepository incidentRepository;
    private final TraceRepositoryService traceRepositoryService;
    private final IncidentCorrelationEngine correlationEngine;

    @Autowired(required = false)
    private DataSource dataSource;

    /**
     * Aggregates real operational health and resource metrics.
     */
    public Map<String, Object> getGlobalOperationalOverview(Long tenantId) {
        Map<String, Object> overview = new LinkedHashMap<>();

        // 1. Backends status
        List<BackendServer> backends = backendServerRepository.findAll();
        long healthyCount = 0;
        long unhealthyCount = 0;
        long openCircuitBreakers = 0;

        for (BackendServer b : backends) {
            BackendRuntimeState state = backendStateTracker.getOrCreate(b);
            if (state.getHealthStatus() == com.smartlb.smartlb_ai.enums.HealthStatus.HEALTHY) {
                healthyCount++;
            } else {
                unhealthyCount++;
            }
            if (state.getCircuitBreakerState() == com.smartlb.smartlb_ai.enums.CircuitBreakerState.OPEN) {
                openCircuitBreakers++;
            }
        }

        overview.put("healthyBackends", healthyCount);
        overview.put("unhealthyBackends", unhealthyCount);
        overview.put("openCircuitBreakers", openCircuitBreakers);

        // 2. Alerts and Incidents count
        long activeAlerts = alertRecordRepository.countByStatusIn(List.of(AlertStatus.OPEN, AlertStatus.ACKNOWLEDGED));
        long activeIncidents = incidentRepository.countByStatus(com.smartlb.smartlb_ai.enums.IncidentStatus.OPEN);
        overview.put("activeAlerts", activeAlerts);
        overview.put("activeIncidents", activeIncidents);

        // 3. JVM and System Metrics (Real measurement, never fabricated)
        MemoryMXBean memoryBean = ManagementFactory.getMemoryMXBean();
        long heapUsed = memoryBean.getHeapMemoryUsage().getUsed();
        long heapMax = memoryBean.getHeapMemoryUsage().getMax();
        long nonHeapUsed = memoryBean.getNonHeapMemoryUsage().getUsed();

        Map<String, Object> jvm = new LinkedHashMap<>();
        jvm.put("heapUsedBytes", heapUsed);
        jvm.put("heapMaxBytes", heapMax);
        jvm.put("heapUtilizationPercent", heapMax > 0 ? (double) heapUsed / heapMax * 100.0 : 0.0);
        jvm.put("nonHeapUsedBytes", nonHeapUsed);

        ThreadMXBean threadBean = ManagementFactory.getThreadMXBean();
        jvm.put("threadCount", threadBean.getThreadCount());
        jvm.put("peakThreadCount", threadBean.getPeakThreadCount());

        long gcCount = 0;
        long gcTimeMs = 0;
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            gcCount += Math.max(0, gc.getCollectionCount());
            gcTimeMs += Math.max(0, gc.getCollectionTime());
        }
        jvm.put("gcCount", gcCount);
        jvm.put("gcTimeMs", gcTimeMs);
        jvm.put("uptimeMs", ManagementFactory.getRuntimeMXBean().getUptime());
        overview.put("jvm", jvm);

        // 4. HikariCP Connection Pool metrics
        Map<String, Object> dbPool = new LinkedHashMap<>();
        if (dataSource instanceof HikariDataSource hikari) {
            HikariPoolMXBean poolMx = hikari.getHikariPoolMXBean();
            if (poolMx != null) {
                dbPool.put("activeConnections", poolMx.getActiveConnections());
                dbPool.put("idleConnections", poolMx.getIdleConnections());
                dbPool.put("totalConnections", poolMx.getTotalConnections());
                dbPool.put("threadsAwaitingConnection", poolMx.getThreadsAwaitingConnection());
            }
        }
        overview.put("databasePool", dbPool);

        // 5. Correlated Incidents
        List<CorrelatedIncident> incidents = correlationEngine.correlateActiveSignals(tenantId);
        overview.put("correlatedIncidents", incidents);

        // 6. Overall System Status
        String systemStatus = "HEALTHY";
        if (openCircuitBreakers > 0 || activeAlerts > 5 || activeIncidents > 0) {
            systemStatus = openCircuitBreakers > 1 || activeIncidents > 1 ? "DEGRADED" : "WARNING";
        }
        overview.put("systemStatus", systemStatus);

        return overview;
    }

    /**
     * Generates actionable operational recommendations for SREs.
     */
    public List<String> generateDiagnosticRecommendations() {
        List<String> recommendations = new ArrayList<>();

        MemoryMXBean memoryBean = ManagementFactory.getMemoryMXBean();
        double heapPct = (double) memoryBean.getHeapMemoryUsage().getUsed() / Math.max(1, memoryBean.getHeapMemoryUsage().getMax());
        if (heapPct > 0.85) {
            recommendations.add("JVM Heap memory utilization is high (" + String.format("%.1f%%", heapPct * 100) + "). Consider tuning -Xmx or evaluating memory profile.");
        }

        if (dataSource instanceof HikariDataSource hikari) {
            HikariPoolMXBean poolMx = hikari.getHikariPoolMXBean();
            if (poolMx != null && poolMx.getThreadsAwaitingConnection() > 0) {
                recommendations.add("Database connection pool contention: " + poolMx.getThreadsAwaitingConnection() + " threads awaiting connections. Check slow queries or pool size.");
            }
        }

        long activeAlerts = alertRecordRepository.countByStatusIn(List.of(AlertStatus.OPEN, AlertStatus.ACKNOWLEDGED));
        if (activeAlerts > 0) {
            recommendations.add("There are " + activeAlerts + " active operational alerts requiring investigation in the Alert Center.");
        }

        if (recommendations.isEmpty()) {
            recommendations.add("All core infrastructure, connection pools, and backend server targets are operating within nominal thresholds.");
        }

        return recommendations;
    }

    /**
     * Generates structured SRE diagnostic findings strictly classified by certainty tier:
     * CONFIRMED_EVIDENCE, PROBABLE_EXPLANATION, DIAGNOSTIC_HYPOTHESIS, or UNKNOWN.
     */
    public List<DiagnosticFinding> generateStructuredDiagnostics() {
        List<DiagnosticFinding> findings = new ArrayList<>();

        // 1. Connection Pool Contention Check
        if (dataSource instanceof HikariDataSource hikari) {
            HikariPoolMXBean poolMx = hikari.getHikariPoolMXBean();
            if (poolMx != null && poolMx.getThreadsAwaitingConnection() > 0) {
                findings.add(DiagnosticFinding.builder()
                    .title("HikariCP Connection Pool Saturation")
                    .classification("CONFIRMED_EVIDENCE")
                    .targetComponent("postgresql")
                    .observedMetrics(Map.of(
                        "threadsAwaitingConnection", poolMx.getThreadsAwaitingConnection(),
                        "activeConnections", poolMx.getActiveConnections(),
                        "totalConnections", poolMx.getTotalConnections()
                    ))
                    .recommendedAction("Increase maximum pool size or optimize long-running queries with missing indexes.")
                    .runbookRef("docs/PRODUCTION_MONITORING_SRE_AND_INCIDENT_RESPONSE.md#runbook-postgresql-outage")
                    .build());
            }
        }

        // 2. Open Circuit Breakers Check
        List<BackendServer> backends = backendServerRepository.findAll();
        long openCircuitBreakers = 0;
        List<String> failedHosts = new ArrayList<>();
        for (BackendServer b : backends) {
            BackendRuntimeState state = backendStateTracker.getOrCreate(b);
            if (state.getCircuitBreakerState() == com.smartlb.smartlb_ai.enums.CircuitBreakerState.OPEN) {
                openCircuitBreakers++;
                failedHosts.add(b.getHost());
            }
        }

        if (openCircuitBreakers > 0) {
            findings.add(DiagnosticFinding.builder()
                .title("Circuit Breaker Tripped on Customer Backend Fleet")
                .classification("CONFIRMED_EVIDENCE")
                .targetComponent("smartlb-routing-proxy")
                .observedMetrics(Map.of(
                    "openCircuitBreakers", openCircuitBreakers,
                    "affectedHosts", failedHosts
                ))
                .recommendedAction("Customer upstream target is failing health probes. Requests automatically rerouted to healthy peers.")
                .runbookRef("docs/PRODUCTION_MONITORING_SRE_AND_INCIDENT_RESPONSE.md#runbook-routing-failure")
                .build());
        }

        // 3. JVM Heap Memory Utilization Check
        MemoryMXBean memoryBean = ManagementFactory.getMemoryMXBean();
        double heapPct = (double) memoryBean.getHeapMemoryUsage().getUsed() / Math.max(1, memoryBean.getHeapMemoryUsage().getMax());
        if (heapPct > 0.85) {
            findings.add(DiagnosticFinding.builder()
                .title("High JVM Memory Saturation")
                .classification("PROBABLE_EXPLANATION")
                .targetComponent("smartlb-backend")
                .observedMetrics(Map.of(
                    "heapUtilizationPercent", String.format("%.1f%%", heapPct * 100),
                    "heapUsedBytes", memoryBean.getHeapMemoryUsage().getUsed(),
                    "heapMaxBytes", memoryBean.getHeapMemoryUsage().getMax()
                ))
                .recommendedAction("Trigger proactive pod scale-out or capture heap dump for memory profiling.")
                .runbookRef("docs/PRODUCTION_MONITORING_SRE_AND_INCIDENT_RESPONSE.md#runbook-high-resource-saturation")
                .build());
        }

        // 4. Active Alerts Correlation
        long activeAlerts = alertRecordRepository.countByStatusIn(List.of(AlertStatus.OPEN, AlertStatus.ACKNOWLEDGED));
        if (activeAlerts > 5) {
            findings.add(DiagnosticFinding.builder()
                .title("Elevated Operational Alert Volume")
                .classification("PROBABLE_EXPLANATION")
                .targetComponent("platform-alerting")
                .observedMetrics(Map.of("activeAlertCount", activeAlerts))
                .recommendedAction("Review Alert Center for correlated telemetry spikes across routing or ingress.")
                .runbookRef("docs/PRODUCTION_MONITORING_SRE_AND_INCIDENT_RESPONSE.md#runbook-high-error-rate")
                .build());
        }

        // 5. Nominal Status
        if (findings.isEmpty()) {
            findings.add(DiagnosticFinding.builder()
                .title("Platform Telemetry Nominal")
                .classification("CONFIRMED_EVIDENCE")
                .targetComponent("platform-fleet")
                .observedMetrics(Map.of("activeBackends", backends.size(), "activeAlerts", activeAlerts))
                .recommendedAction("No action required. Telemetry signals and connection pools are within baseline.")
                .runbookRef("docs/PRODUCTION_MONITORING_SRE_AND_INCIDENT_RESPONSE.md")
                .build());
        }

        return findings;
    }
}
