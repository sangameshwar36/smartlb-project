import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import GlobalFederation from '../pages/GlobalFederation';
import * as AuthContext from '../context/AuthContext';
import federationApi from '../api/federationApi';

vi.mock('../api/federationApi');

describe('GlobalFederation Page', () => {
  const mockTopology = {
    localClusterId: 'us-east-1',
    localRegionName: 'US East (N. Virginia)',
    timestamp: '2026-11-24T12:00:00Z',
    peers: [
      {
        clusterId: 'us-east-1',
        regionName: 'US East (N. Virginia)',
        endpointUrl: 'https://us-east-1.federation.smartlb.ai',
        status: 'HEALTHY',
        activeTrafficSharePercent: 33.34,
        replicationLagMs: 15,
        vectorClock: { 'us-east-1': 105 },
      },
      {
        clusterId: 'eu-central-1',
        regionName: 'Europe (Frankfurt)',
        endpointUrl: 'https://eu-central-1.federation.smartlb.ai',
        status: 'HEALTHY',
        activeTrafficSharePercent: 33.33,
        replicationLagMs: 38,
        vectorClock: { 'eu-central-1': 98 },
      },
      {
        clusterId: 'ap-south-1',
        regionName: 'Asia Pacific (Mumbai)',
        endpointUrl: 'https://ap-south-1.federation.smartlb.ai',
        status: 'HEALTHY',
        activeTrafficSharePercent: 33.33,
        replicationLagMs: 60,
        vectorClock: { 'ap-south-1': 92 },
      },
    ],
    globalTrafficAllocation: {
      'us-east-1': 33.34,
      'eu-central-1': 33.33,
      'ap-south-1': 33.33,
    },
    localVectorClock: { 'us-east-1': 105 },
    crdtMetrics: {
      activeRateLimitTrackers: 24,
      trippedCircuitBreakersCount: 2,
      bannedIpsCount: 7,
      localVectorClockSequence: 105,
    },
  };

  beforeEach(() => {
    vi.clearAllMocks();

    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: {
        id: 1,
        email: 'admin@smartlb.ai',
        role: 'ADMIN',
      },
    });

    federationApi.getTopology.mockResolvedValue({
      data: mockTopology,
    });

    federationApi.evacuateCluster.mockResolvedValue({
      data: {
        status: 'EVACUATED',
        clusterId: 'eu-central-1',
        globalTrafficAllocation: {
          'us-east-1': 50.0,
          'ap-south-1': 50.0,
          'eu-central-1': 0.0,
        },
      },
    });

    federationApi.rebalanceTraffic.mockResolvedValue({
      data: {
        status: 'REBALANCED',
        globalTrafficAllocation: {
          'us-east-1': 33.34,
          'eu-central-1': 33.33,
          'ap-south-1': 33.33,
        },
      },
    });
  });

  it('renders header, local cluster badge, topology cards, and CRDT metrics', async () => {
    render(<GlobalFederation />);

    expect(screen.getByText('Active-Active Multi-Cluster Federation & Global Mesh')).not.toBeNull();

    await waitFor(() => {
      expect(screen.getByText('Local: us-east-1')).not.toBeNull();
      expect(screen.getByText('US East (N. Virginia)')).not.toBeNull();
      expect(screen.getByText('Europe (Frankfurt)')).not.toBeNull();
      expect(screen.getByText('Asia Pacific (Mumbai)')).not.toBeNull();
    });

    // CRDT Metrics
    expect(screen.getByText('CRDT Distributed State Replicator & Split-Brain Protection')).not.toBeNull();
    expect(screen.getByText('CRDT Convergence Active (0 Split-Brain Risk)')).not.toBeNull();
    expect(screen.getByText('24')).not.toBeNull(); // Rate limits
    expect(screen.getByText('2')).not.toBeNull(); // Circuit breakers
    expect(screen.getByText('7')).not.toBeNull(); // Banned IPs
  });

  it('executes regional cluster evacuation with reason and drain period', async () => {
    render(<GlobalFederation />);

    await waitFor(() => {
      expect(screen.getAllByText('Evacuate Regional Traffic').length).toBeGreaterThan(0);
    });

    const evacButtons = screen.getAllByText('Evacuate Regional Traffic');
    // Click evacuate on eu-central-1 (second card)
    fireEvent.click(evacButtons[1]);

    // Check modal opens
    expect(screen.getByText('Evacuate Regional Cluster: eu-central-1')).not.toBeNull();

    const confirmBtn = screen.getByText('Confirm Evacuation');
    fireEvent.click(confirmBtn);

    await waitFor(() => {
      expect(federationApi.evacuateCluster).toHaveBeenCalledWith('eu-central-1', {
        reason: 'Scheduled regional datacenter maintenance',
        drainSeconds: 30,
      });
    });

    await waitFor(() => {
      expect(screen.getByText(/Traffic successfully drained and evacuated from eu-central-1/)).not.toBeNull();
    });
  });

  it('executes global traffic mesh rebalancing for ADMIN users', async () => {
    render(<GlobalFederation />);

    await waitFor(() => {
      expect(screen.getByText('Rebalance Global Mesh')).not.toBeNull();
    });

    const rebalanceBtn = screen.getByText('Rebalance Global Mesh');
    fireEvent.click(rebalanceBtn);

    await waitFor(() => {
      expect(federationApi.rebalanceTraffic).toHaveBeenCalledTimes(1);
    });

    await waitFor(() => {
      expect(screen.getByText('Global active-active mesh traffic rebalanced equally across healthy clusters')).not.toBeNull();
    });
  });

  it('hides administrative evacuation and rebalance controls for non-ADMIN users', async () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: {
        id: 2,
        email: 'developer@example.com',
        role: 'CUSTOMER',
      },
    });

    render(<GlobalFederation />);

    await waitFor(() => {
      expect(screen.getByText('US East (N. Virginia)')).not.toBeNull();
    });

    expect(screen.queryByText('Rebalance Global Mesh')).toBeNull();
    expect(screen.queryByText('Evacuate Regional Traffic')).toBeNull();
  });
});
