import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import HybridMultiCloud from '../pages/HybridMultiCloud';
import * as AuthContext from '../context/AuthContext';
import multiCloudApi from '../api/multiCloudApi';

vi.mock('../api/multiCloudApi');

describe('HybridMultiCloud Component', () => {
  const mockFleetData = {
    edgeAgents: [
      {
        id: 1,
        agentIdentifier: 'slb-ag-001',
        name: 'dc1-primary',
        siteLabel: 'datacenter-sv5',
        status: 'ONLINE',
        cpuUtilizationPct: 22.4,
        memoryUtilizationPct: 54.1,
        localBackendsCount: 4,
        lastHeartbeatAt: new Date().toISOString(),
        registeredAt: new Date().toISOString(),
      },
    ],
    cloudDistribution: {
      AWS: { status: 'HEALTHY', latencyMs: 24.5, costSharePct: 42.0 },
      GCP: { status: 'HEALTHY', latencyMs: 28.2, costSharePct: 31.0 },
      AZURE: { status: 'HEALTHY', latencyMs: 26.0, costSharePct: 19.0 },
      ON_PREMISES: { status: 'HEALTHY', latencyMs: 12.1, costSharePct: 8.0 },
    },
    totalAgentsOnline: 1,
    totalAgentsStale: 0,
    totalAgentsRevoked: 0,
  };

  beforeEach(() => {
    vi.clearAllMocks();

    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      currentTenant: { id: 1, name: 'Acme Corp' },
      user: { id: 10, role: 'ADMIN' },
    });

    multiCloudApi.getFleetSummary.mockResolvedValue({ data: mockFleetData });
  });

  it('renders multi-cloud distribution cards and fleet statistics', async () => {
    render(<HybridMultiCloud />);

    await waitFor(() => {
      expect(screen.getByText('Hybrid Multi-Cloud Fleet & On-Premises Edge')).toBeDefined();
      expect(screen.getByText('AWS EKS & Aurora')).toBeDefined();
      expect(screen.getByText('Google Cloud (GKE)')).toBeDefined();
      expect(screen.getByText('Microsoft Azure (AKS)')).toBeDefined();
      expect(screen.getByText('Hybrid On-Premises')).toBeDefined();
    });

    expect(screen.getByText('slb-ag-001')).toBeDefined();
    expect(screen.getByText('datacenter-sv5')).toBeDefined();
    expect(screen.getByText('4 nodes')).toBeDefined();
    expect(screen.getByText('ONLINE')).toBeDefined();
  });

  it('opens registration modal, registers agent, and reveals one-time token', async () => {
    multiCloudApi.registerAgent.mockResolvedValue({
      data: {
        agentIdentifier: 'slb-ag-new',
        name: 'dc2-backup',
        siteLabel: 'datacenter-frankfurt',
        status: 'ONLINE',
        rawToken: 'slb_agent_secret_token_12345',
        launchCommand: './scripts/smartlb-edge-agent --token slb_agent_secret_token_12345',
      },
    });

    render(<HybridMultiCloud />);

    await waitFor(() => {
      expect(screen.getByText('Register Edge Agent')).toBeDefined();
    });

    fireEvent.click(screen.getByText('Register Edge Agent'));

    expect(screen.getByText('Register New Hybrid Edge Agent')).toBeDefined();

    fireEvent.change(screen.getByPlaceholderText('e.g. dc-us-west-primary'), {
      target: { value: 'dc2-backup' },
    });
    fireEvent.change(screen.getByPlaceholderText('e.g. equinix-sv5-rack4'), {
      target: { value: 'datacenter-frankfurt' },
    });

    fireEvent.click(screen.getByText('Enroll Agent'));

    await waitFor(() => {
      expect(screen.getByText('Edge Agent Successfully Enrolled!')).toBeDefined();
      expect(screen.getByDisplayValue('slb_agent_secret_token_12345')).toBeDefined();
      expect(screen.getByText(/--token slb_agent_secret_token_12345/)).toBeDefined();
    });
  });

  it('invokes revokeAgent API when revoke button is confirmed', async () => {
    window.confirm = vi.fn().mockReturnValue(true);
    multiCloudApi.revokeAgent.mockResolvedValue({});

    render(<HybridMultiCloud />);

    await waitFor(() => {
      expect(screen.getByText('Revoke')).toBeDefined();
    });

    fireEvent.click(screen.getByText('Revoke'));

    await waitFor(() => {
      expect(multiCloudApi.revokeAgent).toHaveBeenCalledWith(1, 'slb-ag-001');
    });
  });
});
