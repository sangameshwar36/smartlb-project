import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import DeveloperSandbox from '../pages/DeveloperSandbox';
import * as AuthContext from '../context/AuthContext';
import developerApi from '../api/developerApi';

vi.mock('../api/developerApi');

describe('DeveloperSandbox Page', () => {
  beforeEach(() => {
    vi.clearAllMocks();

    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: {
        id: 1,
        email: 'dev@smartlb.ai',
        role: 'CUSTOMER',
        activeTenantId: 1,
      },
    });

    developerApi.getApiKeys.mockResolvedValue({
      data: {
        content: [
          {
            id: 1,
            name: 'Primary CLI Token',
            keyPrefix: 'slb_live_test...',
            scopes: ['WEBSITE_READ', 'BACKEND_READ'],
            rateLimitRps: 100,
            revoked: false,
            createdAt: '2026-11-20T10:00:00Z',
          },
        ],
      },
    });

    developerApi.createApiKey.mockResolvedValue({
      data: {
        id: 2,
        name: 'CI/CD Pipeline Token',
        rawSecretKey: 'slb_live_sample_token_xyz987654321',
        scopes: ['WEBSITE_READ', 'BACKEND_READ', 'IAC_APPLY'],
        rateLimitRps: 120,
      },
    });

    developerApi.exportIac.mockResolvedValue({
      data: {
        version: 'smartlb.ai/v1alpha1',
        kind: 'TenantConfiguration',
        metadata: { tenantId: 1, environment: 'production' },
        spec: { websites: [] },
      },
    });

    developerApi.planIac.mockResolvedValue({
      data: {
        tenantId: 1,
        driftDetected: true,
        summary: {
          createCount: 1,
          updateCount: 0,
          deleteCount: 0,
          noChangeCount: 0,
        },
        changes: [
          {
            resourceType: 'WEBSITE',
            resourceName: 'api.example.com',
            action: 'CREATE',
            details: 'Website to be created with 2 backends',
          },
        ],
      },
    });

    developerApi.applyIac.mockResolvedValue({
      data: {
        tenantId: 1,
        status: 'SUCCESS',
        message: 'Reconciled 1 website(s) successfully',
        reconciledWebsites: 1,
        reconciledBackends: 2,
        reconciledEdgeRules: 1,
      },
    });
  });

  it('renders header, tabs, and initial Declarative IaC editor', async () => {
    render(<DeveloperSandbox />);

    expect(screen.getByText('Developer CLI & Declarative IaC Sandbox')).not.toBeNull();
    expect(screen.getByText('Declarative IaC Plan/Apply')).not.toBeNull();
    expect(screen.getByText('API Keys & CLI Setup')).not.toBeNull();
    expect(screen.getByText('Webhook & Event Sandbox')).not.toBeNull();
    expect(screen.getByText('Run Dry-Run Plan')).not.toBeNull();
    expect(screen.getByText('Apply Manifest')).not.toBeNull();
  });

  it('executes dry-run plan and renders drift badges and changes', async () => {
    render(<DeveloperSandbox />);

    const planButton = screen.getByText('Run Dry-Run Plan');
    fireEvent.click(planButton);

    await waitFor(() => {
      expect(developerApi.planIac).toHaveBeenCalledTimes(1);
    });

    await waitFor(() => {
      expect(screen.getByText('Drift Detected')).not.toBeNull();
      expect(screen.getByText('Dry-run plan generated successfully')).not.toBeNull();
      expect(screen.getByText('api.example.com')).not.toBeNull();
      expect(screen.getAllByText('CREATE').length).toBeGreaterThan(0);
    });
  });

  it('executes apply and displays reconciliation message and resource counts', async () => {
    render(<DeveloperSandbox />);

    const applyButton = screen.getByText('Apply Manifest');
    fireEvent.click(applyButton);

    await waitFor(() => {
      expect(developerApi.applyIac).toHaveBeenCalledTimes(1);
    });

    await waitFor(() => {
      expect(screen.getByText('Manifest Successfully Reconciled')).not.toBeNull();
      expect(screen.getByText('Reconciled 1 website(s) successfully')).not.toBeNull();
    });
  });

  it('switches to API Keys tab and generates new live API key', async () => {
    render(<DeveloperSandbox />);

    const keysTab = screen.getByText('API Keys & CLI Setup');
    fireEvent.click(keysTab);

    expect(screen.getByText('Generate API Key for CLI & IaC')).not.toBeNull();
    expect(screen.getByText('smartlb-cli Quickstart')).not.toBeNull();

    const generateBtn = screen.getByText('Generate New Live API Key');
    fireEvent.click(generateBtn);

    await waitFor(() => {
      expect(developerApi.createApiKey).toHaveBeenCalledTimes(1);
    });

    await waitFor(() => {
      expect(screen.getAllByText(/slb_live_sample_token_xyz987654321/).length).toBeGreaterThan(0);
      expect(screen.getByText('NEW API KEY (SHOWN ONCE ONLY)')).not.toBeNull();
    });
  });

  it('switches to Webhook tab and dispatches test event with HMAC header', async () => {
    render(<DeveloperSandbox />);

    const webhooksTab = screen.getByText('Webhook & Event Sandbox');
    fireEvent.click(webhooksTab);

    expect(screen.getByText('Signed Webhook Event Dispatcher')).not.toBeNull();
    expect(screen.getByText('HMAC Signature & Delivery Inspection')).not.toBeNull();

    const dispatchBtn = screen.getByText('Dispatch Test Event & Calculate Signature');
    fireEvent.click(dispatchBtn);

    await waitFor(() => {
      expect(screen.getByText(/t=.*v1=/)).not.toBeNull();
      expect(screen.getByText('200 OK (Simulated Delivery)')).not.toBeNull();
      expect(screen.getByText('Signed test webhook event dispatched successfully!')).not.toBeNull();
    });
  });
});
