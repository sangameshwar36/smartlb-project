import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import Billing from '../pages/Billing';
import * as AuthContext from '../context/AuthContext';
import billingApi from '../api/billingApi';

vi.mock('../api/billingApi');

describe('Billing Page Component', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    billingApi.getActivePlans.mockResolvedValue({
      data: [
        {
          id: 1,
          planKey: 'starter',
          name: 'Starter',
          priceMonthly: 29.0,
          currency: 'USD',
          maxWebsites: 5,
          maxBackendsPerWebsite: 10,
          monthlyRequestQuota: 1000000,
          allowIntelligentRouting: false,
          allowMultiRegion: false,
        },
      ],
    });
    billingApi.getTenantSubscription.mockResolvedValue({
      data: {
        id: 10,
        plan: { planKey: 'starter', name: 'Starter' },
        status: 'ACTIVE',
        currentPeriodStart: '2026-11-01T00:00:00Z',
        currentPeriodEnd: '2026-12-01T00:00:00Z',
      },
    });
    billingApi.getQuotaStatus.mockResolvedValue({
      data: {
        planKey: 'starter',
        planName: 'Starter',
        websiteUsage: 2,
        websiteLimit: 5,
        websiteUsagePercent: 40.0,
        websiteLimitExceeded: false,
        backendUsage: 4,
        backendLimit: 10,
        backendUsagePercent: 40.0,
        backendLimitExceeded: false,
        requestUsage: 25000,
        requestQuota: 1000000,
        requestUsagePercent: 2.5,
        requestQuotaExceeded: false,
        allowIntelligentRouting: false,
        allowMultiRegion: false,
      },
    });
    billingApi.getCurrentUsage.mockResolvedValue({
      data: {
        totalRequests: 25000,
        successfulRequests: 24800,
        failedRequests: 200,
        totalBytesTransferred: 50000000,
        aiPredictionRequests: 10,
        anomalyDetections: 5,
        reportGenerations: 2,
      },
    });
    billingApi.getInvoices.mockResolvedValue({
      data: {
        content: [
          {
            id: 1,
            invoiceNumber: 'INV-202611-0001',
            totalAmount: 29.0,
            currency: 'USD',
            status: 'PAID',
            billingPeriodStart: '2026-10-01T00:00:00Z',
            billingPeriodEnd: '2026-11-01T00:00:00Z',
            dueDate: '2026-11-15T00:00:00Z',
          },
        ],
      },
    });
    billingApi.adminGetBillingOverview.mockResolvedValue({
      data: {
        monthlyRecurringRevenue: 290.0,
        totalCollectedRevenue: 1500.0,
        activeSubscriptions: 10,
        totalTenants: 15,
        totalOutstandingAmount: 0.0,
      },
    });
    billingApi.adminGetAllSubscriptions.mockResolvedValue({
      data: { content: [] },
    });
  });

  it('renders prompt when no tenant is active and not admin', () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      activeTenant: null,
      user: { id: 1, role: 'USER' },
    });

    render(<Billing />);
    expect(screen.getByText('No Active Tenant Selected')).not.toBeNull();
  });

  it('renders subscription and quota details when tenant is active', async () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      activeTenant: { id: 1, name: 'Acme Corp' },
      user: { id: 1, role: 'CUSTOMER' },
    });

    render(<Billing />);
    expect(screen.getByText('SaaS Subscription & Billing Center')).not.toBeNull();
    expect(screen.getByText('Subscription & Quotas')).not.toBeNull();
    expect(screen.getByText('Plan Catalog')).not.toBeNull();
    expect(screen.getByText('Usage Metering')).not.toBeNull();
    expect(screen.getByText('Invoices & Payments')).not.toBeNull();

    await waitFor(() => {
      expect(screen.getByText('Websites Registered')).not.toBeNull();
      expect(screen.getByText('Backend Servers')).not.toBeNull();
      expect(screen.getByText('Monthly Requests')).not.toBeNull();
    });
  });

  it('renders platform overview tab when user has admin role', async () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      activeTenant: null,
      user: { id: 99, role: 'ADMIN' },
    });

    render(<Billing />);
    expect(screen.getByText('SaaS Subscription & Billing Center')).not.toBeNull();
    expect(screen.getByText('Platform SaaS Overview')).not.toBeNull();
  });
});

