import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import FinOpsDashboard from '../pages/FinOpsDashboard';
import * as AuthContext from '../context/AuthContext';
import apiClient from '../api/client';

vi.mock('../api/client', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
  },
}));

describe('FinOpsDashboard Component', () => {
  const mockUserAdmin = { id: 1, email: 'admin@smartlb.ai', role: 'ADMIN' };
  const mockTenant = { id: 1, name: 'Acme Corp', slug: 'acme' };

  beforeEach(() => {
    vi.clearAllMocks();
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: mockUserAdmin,
      activeTenant: mockTenant,
    });

    apiClient.get.mockImplementation((url) => {
      if (url.includes('/finops/summary')) {
        return Promise.resolve({
          data: {
            totalCloudSpend: 346.50,
            totalSaasMrr: 998.00,
            netGrossProfit: 651.50,
            netGrossMarginPercent: 65.3,
            currency: 'USD',
            billingPeriod: '2026-11',
            activeTenantsCount: 3,
            totalPlatformRequests: 3850000,
            totalPlatformBandwidthGb: 38.4,
            spendAnomalyDetected: false,
            serviceBreakdown: [
              { serviceName: 'AWS EKS & EC2 Compute', amount: 168.00, currency: 'USD', percentageOfTotal: 48.5 },
              { serviceName: 'Amazon Aurora PostgreSQL', amount: 82.50, currency: 'USD', percentageOfTotal: 23.8 },
            ],
          },
        });
      }
      if (url.includes('/finops/tenants')) {
        return Promise.resolve({
          data: [
            {
              tenantId: 1,
              tenantName: 'Acme Global Corp',
              tenantSlug: 'acme-global',
              subscriptionPlan: 'Enterprise Plan',
              monthlyRevenue: 499.00,
              totalRequests: 2150000,
              bandwidthGb: 21.4,
              activeBackendServers: 4,
              allocatedCloudCost: 142.50,
              grossMargin: 356.50,
              grossMarginPercent: 71.4,
              costPerMillionRequests: 66.28,
            },
          ],
        });
      }
      if (url.includes('/finops/recommendations')) {
        return Promise.resolve({
          data: [
            {
              recommendationUuid: 'rec_idle_server_502',
              category: 'IDLE_CONTAINERS',
              affectedResource: 'backend-server-502 (10.0.2.14:8080)',
              reason: 'Server in inactive pool with 0 active requests for > 7 days.',
              estimatedMonthlySavings: 18.50,
              confidence: 0.95,
              status: 'OPEN',
            },
          ],
        });
      }
      return Promise.resolve({ data: {} });
    });
  });

  it('renders FinOps header and key KPI summary cards', async () => {
    render(<FinOpsDashboard />);

    expect(screen.getByText(/FinOps & Cloud Unit Economics/i)).not.toBeNull();
    expect(screen.getByText(/Total Cloud Spend/i)).not.toBeNull();
    expect(screen.getByText(/SaaS Platform MRR/i)).not.toBeNull();
    expect(screen.getByText(/Net Gross Profit/i)).not.toBeNull();
    expect(screen.getByText(/Platform Metering/i)).not.toBeNull();
  });

  it('renders cloud infrastructure spend breakdown services', async () => {
    render(<FinOpsDashboard />);

    expect(screen.getByText(/Cloud Infrastructure Spend Breakdown by Service/i)).not.toBeNull();
    expect(screen.getByText('AWS EKS & EC2 Compute')).not.toBeNull();
    expect(screen.getByText('Amazon Aurora PostgreSQL')).not.toBeNull();
  });

  it('renders per-tenant unit economics table with tenant rows', async () => {
    render(<FinOpsDashboard />);

    expect(screen.getByText(/Per-Tenant Unit Economics & Margin Health/i)).not.toBeNull();
    expect(screen.getByText('Acme Global Corp')).not.toBeNull();
    expect(screen.getByText('Enterprise Plan')).not.toBeNull();
  });

  it('renders idle resource pruning recommendations with action buttons', async () => {
    render(<FinOpsDashboard />);

    expect(screen.getByText(/Approval-Gated Idle Resource Pruning & Rightsizing/i)).not.toBeNull();
    expect(screen.getAllByText('Dry-Run Preview').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Apply Pruning').length).toBeGreaterThan(0);
  });

  it('triggers dry-run preview when Dry-Run Preview button is clicked', async () => {
    apiClient.post.mockResolvedValueOnce({
      data: {
        recommendationUuid: 'rec_idle_server_502',
        dryRun: true,
        status: 'DRY_RUN_PREVIEW',
        estimatedMonthlySavings: 18.50,
        affectedResource: 'backend-server-502',
      },
    });

    render(<FinOpsDashboard />);
    const dryRunBtn = screen.getAllByText('Dry-Run Preview')[0];
    fireEvent.click(dryRunBtn);

    await waitFor(() => {
      expect(screen.getByText(/Dry-Run Preview: verified backend-server-502/i)).not.toBeNull();
    });
  });

  it('displays spend anomaly banner when spendAnomalyDetected is true', async () => {
    apiClient.get.mockImplementation((url) => {
      if (url.includes('/finops/summary')) {
        return Promise.resolve({
          data: {
            totalCloudSpend: 540.00,
            totalSaasMrr: 998.00,
            netGrossProfit: 458.00,
            netGrossMarginPercent: 45.9,
            currency: 'USD',
            billingPeriod: '2026-11',
            activeTenantsCount: 3,
            totalPlatformRequests: 3850000,
            totalPlatformBandwidthGb: 38.4,
            spendAnomalyDetected: true,
            spendAnomalyReason: 'Spend anomaly: +38.5% surge over 7-day baseline.',
            serviceBreakdown: [],
          },
        });
      }
      return Promise.resolve({ data: [] });
    });

    render(<FinOpsDashboard />);

    await waitFor(() => {
      expect(screen.getByText(/FinOps Spend Anomaly Detected/i)).not.toBeNull();
      expect(screen.getByText(/Spend anomaly: \+38.5% surge over 7-day baseline/i)).not.toBeNull();
    });
  });
});
