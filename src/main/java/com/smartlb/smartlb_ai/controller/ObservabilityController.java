package com.smartlb.smartlb_ai.controller;

import com.smartlb.smartlb_ai.dto.observability.DiagnosticFinding;
import com.smartlb.smartlb_ai.dto.observability.GameDayScenario;
import com.smartlb.smartlb_ai.dto.observability.ServiceCatalogEntry;
import com.smartlb.smartlb_ai.service.TenantAccessValidator;
import com.smartlb.smartlb_ai.service.observability.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/observability")
@RequiredArgsConstructor
@Slf4j
public class ObservabilityController {

    private final OperationalDiagnosticService diagnosticService;
    private final TraceRepositoryService traceRepositoryService;
    private final StructuredLogService structuredLogService;
    private final SloEngineService sloEngineService;
    private final IncidentCorrelationEngine correlationEngine;
    private final ServiceCatalogService serviceCatalogService;
    private final SreGameDaySimulationService gameDaySimulationService;
    private final TenantAccessValidator accessValidator;

    @GetMapping("/overview")
    public ResponseEntity<Map<String, Object>> getOverview(@RequestParam(required = false) Long tenantId) {
        if (tenantId != null) {
            accessValidator.verifyTenantAccess(tenantId);
        }
        return ResponseEntity.ok(diagnosticService.getGlobalOperationalOverview(tenantId));
    }

    @GetMapping("/traces")
    public ResponseEntity<List<TraceRecord>> getTraces(
        @RequestParam(required = false) Long tenantId,
        @RequestParam(required = false) Long websiteId,
        @RequestParam(required = false, defaultValue = "false") boolean errorsOnly,
        @RequestParam(required = false, defaultValue = "50") int limit
    ) {
        if (tenantId != null) {
            accessValidator.verifyTenantAccess(tenantId);
        }
        return ResponseEntity.ok(traceRepositoryService.queryTraces(tenantId, websiteId, errorsOnly, limit));
    }

    @GetMapping("/traces/{traceId}")
    public ResponseEntity<TraceRecord> getTraceById(@PathVariable String traceId) {
        return traceRepositoryService.findByTraceId(traceId)
            .map(trace -> {
                if (trace.tenantId() != null) {
                    accessValidator.verifyTenantAccess(trace.tenantId());
                }
                return ResponseEntity.ok(trace);
            })
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/logs")
    public ResponseEntity<List<StructuredLogEntry>> getLogs(
        @RequestParam(required = false) Long tenantId,
        @RequestParam(required = false) Long websiteId,
        @RequestParam(required = false) String level,
        @RequestParam(required = false) String traceId,
        @RequestParam(required = false) String search,
        @RequestParam(required = false, defaultValue = "100") int limit
    ) {
        if (tenantId != null) {
            accessValidator.verifyTenantAccess(tenantId);
        }
        return ResponseEntity.ok(structuredLogService.queryLogs(tenantId, websiteId, level, traceId, search, limit));
    }

    @GetMapping("/slos")
    public ResponseEntity<List<SloStatusResponse>> getSlos(
        @RequestParam(required = false) Long tenantId,
        @RequestParam(required = false, defaultValue = "24") int windowHours
    ) {
        if (tenantId != null) {
            accessValidator.verifyTenantAccess(tenantId);
        }
        return ResponseEntity.ok(sloEngineService.evaluateTenantSlos(tenantId, windowHours));
    }

    @GetMapping("/incidents")
    public ResponseEntity<List<CorrelatedIncident>> getCorrelatedIncidents(@RequestParam(required = false) Long tenantId) {
        if (tenantId != null) {
            accessValidator.verifyTenantAccess(tenantId);
        }
        return ResponseEntity.ok(correlationEngine.correlateActiveSignals(tenantId));
    }

    @GetMapping("/diagnostics")
    public ResponseEntity<List<String>> getDiagnostics() {
        return ResponseEntity.ok(diagnosticService.generateDiagnosticRecommendations());
    }

    @GetMapping("/structured-diagnostics")
    public ResponseEntity<List<DiagnosticFinding>> getStructuredDiagnostics() {
        return ResponseEntity.ok(diagnosticService.generateStructuredDiagnostics());
    }

    @GetMapping("/service-catalog")
    public ResponseEntity<List<ServiceCatalogEntry>> getServiceCatalog() {
        return ResponseEntity.ok(serviceCatalogService.getServiceCatalog());
    }

    @GetMapping("/game-day/scenarios")
    public ResponseEntity<List<GameDayScenario.ScenarioDefinition>> getGameDayScenarios() {
        return ResponseEntity.ok(gameDaySimulationService.getScenarios());
    }

    @PostMapping("/game-day/execute")
    public ResponseEntity<GameDayScenario.ExecutionResult> executeGameDayScenario(@RequestParam String scenarioId) {
        return ResponseEntity.ok(gameDaySimulationService.executeScenario(scenarioId));
    }
}

