import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import EdgeRulesStudio from '../pages/EdgeRulesStudio';
import * as AuthContext from '../context/AuthContext';
import apiClient from '../api/client';

vi.mock('../api/client', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    delete: vi.fn(),
  },
}));

describe('EdgeRulesStudio Component', () => {
  const mockUserAdmin = { id: 1, email: 'admin@smartlb.ai', role: 'ADMIN' };
  const mockUserCustomer = { id: 2, email: 'customer@acme.com', role: 'CUSTOMER' };
  const mockUserViewer = { id: 3, email: 'viewer@acme.com', role: 'USER' };

  const defaultRulesData = [
    {
      id: 101,
      name: 'Block Malicious Scanners',
      description: 'Block known exploit scanners',
      priority: 1,
      enabled: true,
      pathPattern: '/.env',
      pathMatchType: 'PREFIX',
      httpMethod: 'ALL',
      action: 'BLOCK',
      blockStatusCode: 403,
      hitCount: 1420,
    },
    {
      id: 102,
      name: 'Rate Limit Auth Endpoints',
      description: 'Enforce per-IP rate limiting',
      priority: 5,
      enabled: true,
      pathPattern: '/api/v1/auth/login',
      pathMatchType: 'EXACT',
      httpMethod: 'POST',
      action: 'RATE_LIMIT',
      rateLimitRps: 5.0,
      hitCount: 843,
    },
  ];

  const defaultBotStatsData = {
    totalEvaluated: 12540,
    totalBlocked: 1420,
    totalRateLimited: 843,
    totalChallenged: 45,
    botSignaturesDetected: {
      AUTOMATED_SCANNER: 980,
    },
  };

  beforeEach(() => {
    vi.clearAllMocks();
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({ user: mockUserAdmin });
    apiClient.get.mockImplementation((url) => {
      if (url.includes('bot-stats')) {
        return Promise.resolve({ data: defaultBotStatsData });
      }
      return Promise.resolve({ data: defaultRulesData });
    });
  });

  it('renders studio header, metrics cards, and rules table', async () => {
    render(<EdgeRulesStudio />);

    expect(screen.getByText(/L7 Edge Rules & Bot Defense Studio/i)).not.toBeNull();
    expect(screen.getByText(/Dry-Run Request Simulator/i)).not.toBeNull();
    expect(screen.getByText(/Priority-Ordered Rule Pipeline/i)).not.toBeNull();

    await waitFor(() => {
      expect(screen.getByText('Block Malicious Scanners')).not.toBeNull();
      expect(screen.getByText('Rate Limit Auth Endpoints')).not.toBeNull();
    });
  });

  it('executes dry-run request simulation and displays evaluation result card', async () => {
    apiClient.post.mockResolvedValueOnce({
      data: {
        matched: true,
        matchedRuleId: 101,
        matchedRuleName: 'Block Malicious Scanners',
        matchedRulePriority: 1,
        action: 'BLOCK',
        blockStatus: 403,
        responseBody: '{"error": "Forbidden by Edge Rule"}',
        rewrittenPath: '/.env',
        botScore: 92,
        botRiskLevel: 'HIGH',
        botType: 'AUTOMATED_SCANNER',
      },
    });

    render(<EdgeRulesStudio />);

    const simBtn = screen.getByTestId('simulate-btn');
    fireEvent.click(simBtn);

    await waitFor(() => {
      const resultCard = screen.getByTestId('sim-result-card');
      expect(resultCard).not.toBeNull();
      expect(screen.getByText(/Block Malicious Scanners \(P1\)/i)).not.toBeNull();
      expect(screen.getByText(/92 \/ 100 \(HIGH\) - AUTOMATED_SCANNER/i)).not.toBeNull();
    });
  });

  it('allows ADMIN to open create rule modal and submits new rule', async () => {
    apiClient.post.mockResolvedValueOnce({
      data: {
        id: 105,
        name: 'Block Bad Subnet',
        priority: 2,
        enabled: true,
        action: 'BLOCK',
        hitCount: 0,
      },
    });

    render(<EdgeRulesStudio />);

    const createBtn = screen.getByTestId('create-rule-btn');
    expect(createBtn.disabled).toBe(false);

    fireEvent.click(createBtn);

    expect(screen.getByText(/Create L7 Edge Rule/i)).not.toBeNull();

    const nameInput = screen.getByPlaceholderText(/e\.g\. Block SQL Injection/i);
    fireEvent.change(nameInput, { target: { value: 'Block Bad Subnet' } });

    const submitBtn = screen.getByTestId('submit-rule-btn');
    fireEvent.click(submitBtn);

    await waitFor(() => {
      expect(screen.getByText(/Rule "Block Bad Subnet" created successfully/i)).not.toBeNull();
    });
  });

  it('disables rule creation for non-admin/customer USER role', async () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({ user: mockUserViewer });

    render(<EdgeRulesStudio />);

    const createBtn = screen.getByTestId('create-rule-btn');
    expect(createBtn.disabled).toBe(true);
  });
});
