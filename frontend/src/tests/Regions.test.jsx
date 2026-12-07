import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import Regions from '../pages/Regions';
import * as AuthContext from '../context/AuthContext';
import regionsApi from '../api/regionsApi';

vi.mock('../api/regionsApi');

describe('Regions Page Component', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    regionsApi.getPermittedRegions.mockResolvedValue({
      data: [
        {
          regionId: 'us-east-1',
          name: 'US East (N. Virginia)',
          geographicLocation: 'North America',
          status: 'ACTIVE',
          currentHealthScore: 99.5,
          currentRps: 120,
          maxRpsCapacity: 5000,
        },
      ],
    });
    regionsApi.getRegionalAnalytics.mockResolvedValue({
      data: {
        tenantId: 1,
        totalRequestsAcrossRegions: 1500,
        requestsByRegion: { 'us-east-1': 1500 },
        latencyByRegionMs: { 'us-east-1': 32.5 },
        availabilityByRegionPercent: { 'us-east-1': 99.98 },
      },
    });
    regionsApi.adminListRegions.mockResolvedValue({
      data: [
        {
          regionId: 'us-east-1',
          name: 'US East (N. Virginia)',
          status: 'ACTIVE',
          priority: 1,
          weight: 50,
          currentHealthScore: 100.0,
          currentRps: 200,
          maxRpsCapacity: 5000,
        },
        {
          regionId: 'eu-central-1',
          name: 'Europe (Frankfurt)',
          status: 'ACTIVE',
          priority: 2,
          weight: 50,
          currentHealthScore: 98.0,
          currentRps: 80,
          maxRpsCapacity: 4000,
        },
      ],
    });
    regionsApi.adminGetGlobalRoutingConfig.mockResolvedValue({
      data: {
        strategy: 'PRIMARY_SECONDARY',
        primaryRegionId: 'us-east-1',
        secondaryRegionId: 'eu-central-1',
        failoverThreshold: 3,
        cooldownSeconds: 300,
      },
    });
    regionsApi.adminGetFailoverHistory.mockResolvedValue({
      data: {
        content: [],
        totalElements: 0,
      },
    });
  });

  it('renders header and tenant tabs for regular tenant user', async () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: { id: 1, fullName: 'Tenant User', role: 'USER' },
      activeTenant: { id: 1, name: 'Acme Corp' },
    });

    render(<Regions />);

    expect(screen.getByText('Multi-Region High Availability & Global Traffic')).not.toBeNull();
    expect(screen.getByText('Region Topology')).not.toBeNull();
    expect(screen.getByText('Tenant Regional Performance')).not.toBeNull();

    await waitFor(() => {
      expect(screen.getByText('US East (N. Virginia)')).not.toBeNull();
    });
  });

  it('renders admin controls and GTM tabs when user is admin', async () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: { id: 99, fullName: 'Global Admin', role: 'ADMIN' },
      activeTenant: null,
    });

    render(<Regions />);

    expect(screen.getByText('Multi-Region High Availability & Global Traffic')).not.toBeNull();
    expect(screen.getByText('Register Region')).not.toBeNull();
    expect(screen.getByText('Global Traffic Management (GTM)')).not.toBeNull();
    expect(screen.getByText('Failover Operations')).not.toBeNull();

    await waitFor(() => {
      expect(screen.getByText('US East (N. Virginia)')).not.toBeNull();
      expect(screen.getByText('Europe (Frankfurt)')).not.toBeNull();
    });
  });
});

