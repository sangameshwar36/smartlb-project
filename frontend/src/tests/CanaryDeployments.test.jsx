import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import CanaryDeployments from '../pages/CanaryDeployments';
import * as AuthContext from '../context/AuthContext';
import apiClient from '../api/client';

vi.mock('../api/client', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
  },
}));

describe('CanaryDeployments Component', () => {
  const mockUserAdmin = { id: 1, email: 'admin@smartlb.ai', role: 'ADMIN' };
  const mockTenant = { id: 1, name: 'Acme Corp', slug: 'acme' };

  beforeEach(() => {
    vi.clearAllMocks();
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: mockUserAdmin,
      activeTenant: mockTenant,
    });

    apiClient.get.mockResolvedValue({
      data: {
        status: 'HEALTHY',
        currentWeight: 5,
        canaryVersion: 'v1.1.0-canary',
        stableVersion: 'v1.0.0',
        baselineErrorRate: 0.05,
        canaryErrorRate: 0.07,
        errorRateDelta: 0.02,
        baselineP99LatencyMs: 42.0,
        canaryP99LatencyMs: 44.5,
        latencyRegressionPct: 5.95,
        circuitBreakerTripped: false,
        healthy: true,
        abortReason: null,
        lastEvaluatedAt: new Date().toISOString(),
      },
    });
  });

  it('renders Canary Traffic Migration & DNS Cutover header and key telemetry cards', async () => {
    render(<CanaryDeployments />);

    expect(screen.getByText(/Canary Traffic Migration & DNS Cutover/i)).not.toBeNull();
    expect(screen.getByText(/Canary Traffic Weight/i)).not.toBeNull();
    expect(screen.getByText(/5xx Error Rate Delta/i)).not.toBeNull();
    expect(screen.getByText(/P99 Latency Regression/i)).not.toBeNull();
    expect(screen.getByText(/Circuit Breaker/i)).not.toBeNull();
  });

  it('renders all progressive weight buttons: 0%, 5%, 20%, 50%, 100%', async () => {
    render(<CanaryDeployments />);

    expect(screen.getByText('0% (Stable Only)')).not.toBeNull();
    expect(screen.getByText('5% (Initial Smoke)')).not.toBeNull();
    expect(screen.getByText('20% (Confidence)')).not.toBeNull();
    expect(screen.getByText('50% (High Load)')).not.toBeNull();
    expect(screen.getByText('100% (Promote)')).not.toBeNull();
  });

  it('updates traffic weight when a stage button is clicked', async () => {
    apiClient.post.mockResolvedValueOnce({
      data: {
        status: 'IN_PROGRESS',
        currentWeight: 20,
        canaryVersion: 'v1.1.0-canary',
        stableVersion: 'v1.0.0',
        baselineErrorRate: 0.05,
        canaryErrorRate: 0.06,
        errorRateDelta: 0.01,
        baselineP99LatencyMs: 42.0,
        canaryP99LatencyMs: 43.0,
        latencyRegressionPct: 2.38,
        circuitBreakerTripped: false,
        healthy: true,
        abortReason: null,
      },
    });

    render(<CanaryDeployments />);
    const stage20Btn = screen.getByText('20% (Confidence)');
    fireEvent.click(stage20Btn);

    await waitFor(() => {
      expect(screen.getByText(/Canary traffic split successfully updated to 20%/i)).not.toBeNull();
    });
  });

  it('triggers emergency abort and restores 100% stable traffic on abort button click', async () => {
    apiClient.post.mockResolvedValueOnce({
      data: {
        status: 'ROLLED_BACK',
        currentWeight: 0,
        canaryVersion: 'v1.1.0-canary',
        stableVersion: 'v1.0.0',
        abortReason: 'Emergency operator manual abort',
        healthy: false,
      },
    });

    render(<CanaryDeployments />);
    const abortBtn = screen.getByText(/Emergency Abort & Rollback/i);
    fireEvent.click(abortBtn);

    await waitFor(() => {
      expect(screen.getByText(/Canary deployment aborted/i)).not.toBeNull();
    });
  });

  it('displays custom domains with DNS TXT challenge records and status badges', async () => {
    render(<CanaryDeployments />);

    expect(screen.getByText('shop.tenant.com')).not.toBeNull();
    expect(screen.getByText('api.tenant.com')).not.toBeNull();
    expect(screen.getByText('PENDING DNS')).not.toBeNull();
    expect(screen.getAllByText(/ingress.smartlb.ai/i).length).toBeGreaterThan(0);
  });

  it('allows verifying a pending DNS custom domain', async () => {
    apiClient.post.mockResolvedValueOnce({
      data: {
        domainId: 102,
        domain: 'api.tenant.com',
        status: 'ACTIVE',
        verified: true,
      },
    });

    render(<CanaryDeployments />);
    const verifyBtn = screen.getByText('Verify DNS Record');
    fireEvent.click(verifyBtn);

    await waitFor(() => {
      expect(screen.getByText(/DNS challenge verified successfully/i)).not.toBeNull();
    });
  });

  it('does not claim success when the DNS challenge record is missing', async () => {
    apiClient.post.mockResolvedValueOnce({
      data: {
        domainId: 102,
        domain: 'api.tenant.com',
        status: 'PENDING_DNS',
        verified: false,
        message: 'DNS verification pending. Please create a TXT record for _smartlb-challenge.api.tenant.com',
      },
    });

    render(<CanaryDeployments />);
    fireEvent.click(screen.getByText('Verify DNS Record'));

    await waitFor(() => {
      expect(screen.getByText(/DNS verification pending/i)).not.toBeNull();
    });
    expect(screen.queryByText(/DNS challenge verified successfully/i)).toBeNull();
  });
});
