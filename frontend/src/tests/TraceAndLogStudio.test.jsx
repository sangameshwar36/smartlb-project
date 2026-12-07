import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import TraceAndLogStudio from '../pages/TraceAndLogStudio';
import * as AuthContext from '../context/AuthContext';
import telemetryApi from '../api/telemetryApi';

vi.mock('../api/telemetryApi');

describe('TraceAndLogStudio Page', () => {
  const mockWaterfall = {
    traceId: 'tr-prod-998811',
    tenantId: 1,
    domain: 'api.smartlb.ai',
    httpMethod: 'GET',
    path: '/api/v1/checkout/quote',
    totalDurationMs: 142,
    statusCode: 200,
    success: true,
    bottleneckHop: '6. Upstream Backend Proxy',
    hops: [
      { hopName: '1. Ingress & WAF Inspection', startOffsetMs: 0, durationMs: 8, status: 'SUCCESS', onCriticalPath: false },
      { hopName: '2. L7 Edge Rules Engine', startOffsetMs: 8, durationMs: 12, status: 'SUCCESS', onCriticalPath: false },
      { hopName: '3. Bot & Client Fingerprint', startOffsetMs: 20, durationMs: 10, status: 'SUCCESS', onCriticalPath: false },
      { hopName: '4. ML Workload Predictor', startOffsetMs: 30, durationMs: 22, status: 'SUCCESS', onCriticalPath: false },
      { hopName: '5. Routing Policy Selector', startOffsetMs: 52, durationMs: 8, status: 'SUCCESS', onCriticalPath: false },
      { hopName: '6. Upstream Backend Proxy', startOffsetMs: 60, durationMs: 82, status: 'SUCCESS', onCriticalPath: true },
    ],
  };

  const mockReplayResult = {
    traceId: 'tr-prod-998811',
    tenantId: 1,
    originalAction: 'FORWARD_UPSTREAM',
    originalTargetBackend: 'api-primary-us',
    originalStatusCode: 200,
    originalLatencyMs: 142,
    replayedAction: 'BLOCKED',
    replayedTargetBackend: 'NONE (BLOCKED_AT_EDGE)',
    replayedStatusCode: 403,
    simulatedLatencyMs: 2,
    matchedEdgeRule: 'Block suspicious scraper tokens',
    verdict: 'POLICY_BLOCKED',
    diffSummary: 'Request previously returned 200, but is now BLOCKED at edge by rule: Block suspicious scraper tokens',
  };

  beforeEach(() => {
    vi.clearAllMocks();

    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: {
        id: 1,
        email: 'engineer@smartlb.ai',
        role: 'CUSTOMER',
        activeTenantId: 1,
      },
    });

    telemetryApi.getTraceWaterfall.mockResolvedValue({
      data: mockWaterfall,
    });

    telemetryApi.replayTrace.mockResolvedValue({
      data: mockReplayResult,
    });
  });

  it('renders header, PII redaction shield badge, tabs, and initial waterfall view', async () => {
    render(<TraceAndLogStudio />);

    expect(screen.getByText('Live Log Stream & Trace Waterfall Replay Studio')).not.toBeNull();
    expect(screen.getByText('Zero-Trust PII Redacted')).not.toBeNull();
    expect(screen.getByText('Trace Waterfall & Replay')).not.toBeNull();
    expect(screen.getByText('Live SSE Log Tail')).not.toBeNull();

    // Waterfall components
    expect(screen.getByText('W3C Distributed Trace Waterfall')).not.toBeNull();
    expect(screen.getByText('1. Ingress & WAF Inspection')).not.toBeNull();
    expect(screen.getAllByText('6. Upstream Backend Proxy').length).toBeGreaterThan(0);
  });

  it('executes What-If trace replay simulation and renders comparison card', async () => {
    render(<TraceAndLogStudio />);

    const replayBtn = screen.getByText('Replay Trace Against Current Rules');
    fireEvent.click(replayBtn);

    await waitFor(() => {
      expect(telemetryApi.replayTrace).toHaveBeenCalledWith(1, 'tr-prod-998811', {
        simulateEdgeRules: true,
        simulateRoutingStrategy: true,
      });
    });

    await waitFor(() => {
      expect(screen.getByText('POLICY_BLOCKED')).not.toBeNull();
      expect(screen.getByText(/Request previously returned 200, but is now BLOCKED at edge/)).not.toBeNull();
      expect(screen.getByText('Trace replay simulation completed successfully')).not.toBeNull();
    });
  });

  it('switches to Live SSE Log Tail tab and tests pause/resume stream toggle', async () => {
    render(<TraceAndLogStudio />);

    const logsTab = screen.getByText('Live SSE Log Tail');
    fireEvent.click(logsTab);

    expect(screen.getByText('Pause Stream')).not.toBeNull();
    expect(screen.getByText('Clear Console')).not.toBeNull();
    expect(screen.getByText('All Levels')).not.toBeNull();

    // Click Pause Stream
    const pauseBtn = screen.getByText('Pause Stream');
    fireEvent.click(pauseBtn);
    expect(screen.getByText('Resume Stream')).not.toBeNull();

    // Clear console
    const clearBtn = screen.getByText('Clear Console');
    fireEvent.click(clearBtn);
    expect(screen.getByText('No log events matched current filters.')).not.toBeNull();
  });
});
