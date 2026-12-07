import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import Observability from '../pages/Observability';
import * as AuthContext from '../context/AuthContext';
import observabilityApi from '../api/observabilityApi';

vi.mock('../api/observabilityApi');

describe('Observability & SRE Page Component', () => {
  beforeEach(() => {
    vi.clearAllMocks();

    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: {
        id: 1,
        email: 'sre@example.com',
        role: 'ADMIN',
        activeTenantId: 1,
      },
    });

    observabilityApi.getOverview.mockResolvedValue({
      data: {
        healthyBackends: 5,
        unhealthyBackends: 1,
        openCircuitBreakers: 0,
        activeAlerts: 2,
        activeIncidents: 1,
        jvm: {
          heapUsedBytes: 524288000,
          heapMaxBytes: 1073741824,
          heapUtilizationPercent: 48.8,
          nonHeapUsedBytes: 67108864,
          threadCount: 42,
          peakThreadCount: 55,
          gcCount: 12,
          gcTimeMs: 140,
          uptimeMs: 7200000,
        },
        databasePool: {
          activeConnections: 3,
          idleConnections: 7,
          totalConnections: 10,
          threadsAwaitingConnection: 0,
        },
        correlatedIncidents: [
          {
            correlationId: 'inc-corr-1',
            tenantId: 1,
            websiteId: 10,
            severity: 'HIGH',
            title: 'Upstream Latency Spike & Saturation',
            rootCauseHypothesis: 'Backend pool overloaded with queuing delays',
            contributingFactors: ['High P99 latency', 'Elevated active connections'],
            affectedComponents: ['website:10', 'backend:5'],
            recommendedActions: ['Scale out backend replicas', 'Check database query latency'],
            lastObserved: '2026-11-13T10:00:00Z',
          },
        ],
      },
    });

    observabilityApi.getDiagnostics.mockResolvedValue({
      data: [
        'JVM Heap utilization is healthy (48.8%) with low GC pause pressure.',
        'Connection pool utilization is optimal (3/10 active connections).',
      ],
    });

    observabilityApi.getStructuredDiagnostics = vi.fn().mockResolvedValue({
      data: [
        {
          title: 'Platform Telemetry Nominal',
          classification: 'CONFIRMED_EVIDENCE',
          targetComponent: 'platform-fleet',
          observedMetrics: { activeBackends: 5, activeAlerts: 2 },
          recommendedAction: 'No action required.',
          runbookRef: 'docs/PRODUCTION_MONITORING_SRE_AND_INCIDENT_RESPONSE.md',
        },
      ],
    });

    observabilityApi.getTraces.mockResolvedValue({
      data: [
        {
          traceId: '4bf92f3577b34da6a3ce929d0e0e4736',
          tenantId: 1,
          websiteId: 10,
          domain: 'api.example.com',
          rootOperation: 'HTTP GET /api/v1/orders',
          timestamp: '2026-11-13T10:15:00Z',
          totalDurationMs: 45,
          statusCode: 200,
          success: true,
          spans: [
            {
              spanId: '00f067aa0ba902b7',
              parentSpanId: null,
              operationName: 'gateway.ingress',
              durationMs: 45,
              status: 'OK',
              tags: { 'http.method': 'GET', 'http.target': '/api/v1/orders' },
            },
            {
              spanId: '5c0e171dae29e924',
              parentSpanId: '00f067aa0ba902b7',
              operationName: 'routing.strategy',
              durationMs: 2,
              status: 'OK',
              tags: { 'routing.strategy': 'ROUND_ROBIN' },
            },
            {
              spanId: '3a1e129dfe54b610',
              parentSpanId: '00f067aa0ba902b7',
              operationName: 'upstream.proxy',
              durationMs: 38,
              status: 'OK',
              tags: { 'upstream.url': 'http://10.0.1.5:8080' },
            },
          ],
        },
      ],
    });

    observabilityApi.getTraceById.mockResolvedValue({
      data: {
        traceId: '4bf92f3577b34da6a3ce929d0e0e4736',
        tenantId: 1,
        websiteId: 10,
        domain: 'api.example.com',
        rootOperation: 'HTTP GET /api/v1/orders',
        totalDurationMs: 45,
        statusCode: 200,
        success: true,
        spans: [
          {
            spanId: '00f067aa0ba902b7',
            operationName: 'gateway.ingress',
            durationMs: 45,
            status: 'OK',
          },
        ],
      },
    });

    observabilityApi.getLogs.mockResolvedValue({
      data: [
        {
          id: 'log-1',
          timestamp: '2026-11-13T10:15:00Z',
          level: 'INFO',
          serviceName: 'smartlb-reverse-proxy',
          environment: 'production',
          traceId: '4bf92f3577b34da6a3ce929d0e0e4736',
          operationName: 'proxy.dispatch',
          message: 'Forwarded request with key [REDACTED_API_KEY] successfully',
          metadata: { websiteId: '10' },
        },
      ],
    });

    observabilityApi.getSlos.mockResolvedValue({
      data: [
        {
          sloId: 1,
          name: 'Public API 99.9% High Availability',
          sliType: 'AVAILABILITY',
          targetValue: 99.9,
          currentValue: 99.94,
          compliant: true,
          remainingErrorBudgetPct: 82.5,
          burnRate: 0.45,
          status: 'HEALTHY',
        },
      ],
    });

    observabilityApi.getIncidents.mockResolvedValue({
      data: [
        {
          correlationId: 'inc-corr-1',
          title: 'Upstream Latency Spike & Saturation',
          severity: 'HIGH',
          rootCauseHypothesis: 'Backend pool overloaded with queuing delays',
          contributingFactors: ['High P99 latency'],
          affectedComponents: ['website:10'],
          recommendedActions: ['Scale out backend replicas'],
          lastObserved: '2026-11-13T10:00:00Z',
        },
      ],
    });

    observabilityApi.getServiceCatalog = vi.fn().mockResolvedValue({
      data: [
        {
          serviceId: 'smartlb-backend',
          name: 'SmartLB-AI Control Plane & Core Backend',
          description: 'Spring Boot 4 / Java 21 REST API',
          environment: 'production',
          version: 'v1.0.0',
          criticality: 'TIER_1_MISSION_CRITICAL',
          dependencies: ['postgresql', 'redis'],
          healthStatus: 'HEALTHY',
          monitoringStatus: 'ACTIVE',
          ownership: 'Platform Core Team',
          runbookRef: 'runbook-backend-outage',
          infrastructureType: 'PLATFORM',
        },
      ],
    });

    observabilityApi.getGameDayScenarios = vi.fn().mockResolvedValue({
      data: [
        {
          scenarioId: 'CUSTOMER_BACKEND_UNAVAILABLE',
          title: 'Customer Backend Server Outage & Fast Failover',
          description: 'Simulates sudden failure of one customer backend server in a pool.',
          targetComponent: 'customer-backend',
          simulatedFault: '5 consecutive connection timeouts',
          safetyGuards: 'Healthy peers handle traffic; circuit breaker trips < 2s',
          expectedAlerts: ['BACKEND_UNHEALTHY'],
        },
      ],
    });

    observabilityApi.executeGameDayScenario = vi.fn().mockResolvedValue({
      data: {
        executionId: 'gameday-test-123',
        scenarioId: 'CUSTOMER_BACKEND_UNAVAILABLE',
        environment: 'staging',
        success: true,
        status: 'COMPLETED',
        detectionTimeMs: 1250,
        alertDeliveryTimeMs: 350,
        mitigationTimeMs: 2100,
        recoveryTimeMs: 4500,
        dataLossPercentage: 0.0,
        customerImpactAssessment: 'Zero dropped customer requests.',
        postMortemNotes: 'Drill passed successfully.',
      },
    });
  });

  it('renders overview tab with system health, KPIs, and diagnostic recommendations', async () => {
    render(<Observability />);

    expect(screen.getByText(/Advanced Observability & SRE/i)).not.toBeNull();

    await waitFor(() => {
      expect(screen.getByText(/Operational SRE Diagnostic Recommendations/i)).not.toBeNull();
      expect(screen.getByText(/JVM Heap utilization is healthy/i)).not.toBeNull();
    });

    expect(screen.getByText(/Backend Health/i)).not.toBeNull();
    expect(screen.getByText('5')).not.toBeNull(); // 5 healthy backends
    expect(screen.getByText(/Circuit Breakers/i)).not.toBeNull();
    expect(screen.getByText(/HikariCP Connection Pool/i)).not.toBeNull();
  });

  it('navigates to Distributed Tracing tab and displays trace rows and waterfall modal', async () => {
    render(<Observability />);

    const traceTabBtn = screen.getByRole('button', { name: /Distributed Tracing/i });
    fireEvent.click(traceTabBtn);

    await waitFor(() => {
      expect(observabilityApi.getTraces).toHaveBeenCalled();
    });

    expect(await screen.findByText(/HTTP GET \/api\/v1\/orders/i)).not.toBeNull();
    expect(screen.getByText('200')).not.toBeNull();

    // Click Waterfall View button
    const waterfallBtn = screen.getByRole('button', { name: /Waterfall View/i });
    fireEvent.click(waterfallBtn);

    await waitFor(() => {
      expect(screen.getByText(/Trace Waterfall: 4bf92f3577b34da6a3ce929d0e0e4736/i)).not.toBeNull();
      expect(screen.getByText(/gateway.ingress/i)).not.toBeNull();
      expect(screen.getAllByText(/routing.strategy/i).length).toBeGreaterThan(0);
      expect(screen.getByText(/upstream.proxy/i)).not.toBeNull();
    });
  });

  it('navigates to Structured Logs tab and verifies sanitized log messages', async () => {
    render(<Observability />);

    const logsTabBtn = screen.getByRole('button', { name: /Structured Logs/i });
    fireEvent.click(logsTabBtn);

    await waitFor(() => {
      expect(observabilityApi.getLogs).toHaveBeenCalled();
    });

    expect(await screen.findByText(/Forwarded request with key \[REDACTED_API_KEY\] successfully/i)).not.toBeNull();
    expect(screen.getByText(/Zero-Trust Redaction Engine Active/i)).not.toBeNull();
  });

  it('navigates to SLOs & Error Budgets tab and displays compliance and burn rate', async () => {
    render(<Observability />);

    const slosTabBtn = screen.getByRole('button', { name: /SLOs & Error Budgets/i });
    fireEvent.click(slosTabBtn);

    await waitFor(() => {
      expect(observabilityApi.getSlos).toHaveBeenCalled();
    });

    expect(await screen.findByText(/Public API 99.9% High Availability/i)).not.toBeNull();
    expect(screen.getByText('HEALTHY')).not.toBeNull();
    expect(screen.getByText('82.5%')).not.toBeNull();
    expect(screen.getByText(/0.45x/i)).not.toBeNull();
  });

  it('navigates to Incident Correlation tab and renders root cause hypothesis', async () => {
    render(<Observability />);

    const incidentsTabBtn = screen.getByRole('button', { name: /Incident Correlation/i });
    fireEvent.click(incidentsTabBtn);

    await waitFor(() => {
      expect(observabilityApi.getIncidents).toHaveBeenCalled();
    });

    expect(await screen.findByText(/Upstream Latency Spike & Saturation/i)).not.toBeNull();
    expect(screen.getByText(/Backend pool overloaded with queuing delays/i)).not.toBeNull();
    expect(screen.getByText(/Scale out backend replicas/i)).not.toBeNull();
  });

  it('navigates to Prometheus Metrics tab and renders metric descriptions and scrape endpoint', async () => {
    render(<Observability />);

    const metricsTabBtn = screen.getByRole('button', { name: /Prometheus Metrics/i });
    fireEvent.click(metricsTabBtn);

    expect(await screen.findByText(/Prometheus Metrics & Micrometer Instrumentation/i)).not.toBeNull();
    expect(screen.getByText(/Endpoint: \/actuator\/prometheus/i)).not.toBeNull();
    expect(screen.getByText(/smartlb.requests.total/i)).not.toBeNull();
  });

  it('navigates to Service Catalog tab and renders microservice inventory', async () => {
    render(<Observability />);

    const catalogTabBtn = screen.getByRole('button', { name: /Service Catalog/i });
    fireEvent.click(catalogTabBtn);

    await waitFor(() => {
      expect(observabilityApi.getServiceCatalog).toHaveBeenCalled();
    });

    expect(await screen.findByText(/SmartLB-AI Control Plane & Core Backend/i)).not.toBeNull();
    expect(screen.getByText(/smartlb-backend/i)).not.toBeNull();
    expect(screen.getByText(/TIER_1_MISSION_CRITICAL/i)).not.toBeNull();
    expect(screen.getByText(/Platform Core Team/i)).not.toBeNull();
  });

  it('navigates to SRE Game Days tab and executes a failure simulation drill', async () => {
    render(<Observability />);

    const gamedayTabBtn = screen.getByRole('button', { name: /SRE Game Days & Runbooks/i });
    fireEvent.click(gamedayTabBtn);

    await waitFor(() => {
      expect(observabilityApi.getGameDayScenarios).toHaveBeenCalled();
    });

    expect(await screen.findByText(/Customer Backend Server Outage & Fast Failover/i)).not.toBeNull();

    // Trigger simulation
    const executeBtn = screen.getByRole('button', { name: /Execute Staging Drill/i });
    fireEvent.click(executeBtn);

    await waitFor(() => {
      expect(observabilityApi.executeGameDayScenario).toHaveBeenCalledWith('CUSTOMER_BACKEND_UNAVAILABLE');
    });

    expect(await screen.findByText(/Execution ID: gameday-test-123/i)).not.toBeNull();
    expect(screen.getByText(/Detection Time:/i)).not.toBeNull();
    expect(screen.getByText('1250 ms')).not.toBeNull();
  });
});
