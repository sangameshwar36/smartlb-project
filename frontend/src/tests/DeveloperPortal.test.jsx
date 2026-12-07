import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import DeveloperPortal from '../pages/DeveloperPortal';
import * as AuthContext from '../context/AuthContext';
import developerApi from '../api/developerApi';
import { SmartLbClient } from '../sdk/smartlb-sdk';

vi.mock('../api/developerApi');

describe('DeveloperPortal Page and SmartLbClient SDK', () => {
  beforeEach(() => {
    vi.clearAllMocks();

    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: {
        id: 1,
        email: 'developer@example.com',
        role: 'CUSTOMER',
        activeTenantId: 1,
      },
    });

    developerApi.getAnalytics.mockResolvedValue({
      data: {
        totalRequests: 12500,
        successfulRequests: 12480,
        failedRequests: 20,
        rateLimitViolations: 3,
        averageLatencyMs: 42.5,
        requestsByEndpoint: { '/api/v1/websites': 8000, '/api/v1/servers': 4500 },
        requestsByStatusCode: { '200': 12480, '429': 3, '500': 17 },
        webhookSuccessCount: 15,
        webhookFailureCount: 1,
      },
    });

    developerApi.getApiKeys.mockResolvedValue({
      data: {
        content: [
          {
            id: 1,
            name: 'Production Key',
            keyPrefix: 'slb_live_prod1234...',
            scopes: ['WEBSITE_READ', 'BACKEND_READ'],
            rateLimitRps: 60,
            revoked: false,
            createdAt: '2026-11-10T12:00:00Z',
          },
        ],
      },
    });

    developerApi.getWebhooks.mockResolvedValue({
      data: {
        content: [
          {
            id: 10,
            targetUrl: 'https://example.com/webhooks/smartlb',
            description: 'Incident alerting hook',
            subscribedEvents: ['backend.health.changed', 'scaling.completed'],
            active: true,
            failureCount: 0,
          },
        ],
      },
    });

    developerApi.getDeliveries.mockResolvedValue({
      data: {
        content: [
          {
            id: 100,
            eventType: 'backend.health.changed',
            dispatchedAt: '2026-11-13T10:00:00Z',
            status: 'SUCCESS',
            responseStatusCode: 200,
            attemptCount: 1,
            responseBodySnippet: 'OK',
          },
        ],
      },
    });

    developerApi.getOpenApiSpec.mockResolvedValue({
      data: {
        openapi: '3.0.3',
        info: { title: 'SmartLB-AI REST API', version: '1.0.0' },
      },
    });

    developerApi.getUsageLogs.mockResolvedValue({
      data: {
        content: [
          {
            id: 50,
            timestamp: '2026-11-13T10:05:00Z',
            httpMethod: 'GET',
            endpoint: '/api/v1/websites',
            statusCode: 200,
            latencyMs: 38,
            clientIp: '198.51.100.4',
          },
        ],
      },
    });
  });

  it('renders the Developer Platform header and quickstart cards', async () => {
    render(<DeveloperPortal />);

    expect(screen.getByText(/Developer Platform & API Management/i)).not.toBeNull();

    await waitFor(() => {
      expect(screen.getByText('12,500')).not.toBeNull();
      expect(screen.getByText(/API Quickstart & Authentication/i)).not.toBeNull();
      expect(screen.getByText(/cURL Quickstart/i)).not.toBeNull();
    });
  });

  it('navigates to API Keys tab and displays existing keys', async () => {
    render(<DeveloperPortal />);

    const keysTab = screen.getByRole('button', { name: /API Keys/i });
    fireEvent.click(keysTab);

    await waitFor(() => {
      expect(screen.getByText('Production Key')).not.toBeNull();
      expect(screen.getByText('slb_live_prod1234...')).not.toBeNull();
      expect(screen.getByText('Generate New API Key')).not.toBeNull();
    });
  });

  it('opens Generate API Key modal when button is clicked', async () => {
    render(<DeveloperPortal />);

    const keysTab = screen.getByRole('button', { name: /API Keys/i });
    fireEvent.click(keysTab);

    await waitFor(() => {
      expect(screen.getByText('Generate New API Key')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Generate New API Key'));

    await waitFor(() => {
      expect(screen.getByText(/Key Name/i)).not.toBeNull();
      expect(screen.getByText(/Scopes & Permissions/i)).not.toBeNull();
    });
  });

  it('navigates to Webhooks tab and displays endpoints and deliveries', async () => {
    render(<DeveloperPortal />);

    const webhooksTab = screen.getByRole('button', { name: /Webhooks & Events/i });
    fireEvent.click(webhooksTab);

    await waitFor(() => {
      expect(screen.getByText('https://example.com/webhooks/smartlb')).not.toBeNull();
      expect(screen.getByText('Incident alerting hook')).not.toBeNull();
      expect(screen.getByText('Test Ping')).not.toBeNull();
      expect(screen.getByText('Recent Webhook Deliveries')).not.toBeNull();
      expect(screen.getAllByText('backend.health.changed').length).toBeGreaterThan(0);
    });
  });

  it('navigates to SDK & Code Examples tab', async () => {
    render(<DeveloperPortal />);

    const sdkTab = screen.getByRole('button', { name: /SDK & Code Examples/i });
    fireEvent.click(sdkTab);

    await waitFor(() => {
      expect(screen.getByText(/SmartLB-AI Official JavaScript \/ TypeScript SDK/i)).not.toBeNull();
      expect(screen.getByText(/verifyWebhookSignature/i)).not.toBeNull();
    });
  });

  it('verifies SmartLbClient constructor and request configuration', async () => {
    const client = new SmartLbClient({ apiKey: 'slb_live_secret123', baseUrl: 'https://api.smartlb.ai/api/v1' });
    expect(client.apiKey).toBe('slb_live_secret123');
    expect(client.baseUrl).toBe('https://api.smartlb.ai/api/v1');

    // Verification that missing apiKey throws an Error
    expect(() => new SmartLbClient({})).toThrow('SmartLbClient: apiKey is required');
  });
});
