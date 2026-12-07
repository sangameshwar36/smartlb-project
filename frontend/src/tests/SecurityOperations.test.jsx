import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import SecurityOperations from '../pages/SecurityOperations';
import * as AuthContext from '../context/AuthContext';
import securityApi from '../api/securityApi';

vi.mock('../api/securityApi');

describe('SecurityOperations Component', () => {
  const mockOverview = {
    totalActiveThreats: 5,
    blockedRequestsCount: 142,
    wafInterceptionsCount: 38,
    mfaAdoptionRatePercent: 88.5,
    activeSessionsCount: 12,
    threatsBySeverity: { HIGH: 3, CRITICAL: 2 },
    wafEventsByType: { SQL_INJECTION: 20, CROSS_SITE_SCRIPTING: 18 },
    activeSecurityNotices: [
      'Zero-Trust perimeter continuously evaluating every incoming payload and token',
      'HSTS and strict security headers active',
    ],
  };

  const mockThreats = [
    {
      indicatorUuid: 'threat-uuid-001',
      indicatorType: 'MALICIOUS_IP',
      indicatorValue: '198.51.100.44',
      severity: 'CRITICAL',
      reputationScore: 92,
      sourceFeedName: 'Global Intelligence Feed',
      description: 'Distributed brute force source',
      active: true,
    },
  ];

  const mockIpRules = [
    {
      ruleUuid: 'rule-uuid-001',
      cidrBlock: '203.0.113.0/24',
      action: 'DENY',
      description: 'Abusive subnet',
      createdBy: 'admin@platform.com',
      active: true,
    },
  ];

  const mockWafStats = {
    SQL_INJECTION: 20,
    CROSS_SITE_SCRIPTING: 18,
    PATH_TRAVERSAL: 5,
    COMMAND_INJECTION: 2,
  };

  const mockSessions = [
    {
      sessionUuid: 'sess_12345678',
      clientIp: '198.51.100.12',
      userAgent: 'Mozilla/5.0 Macintosh',
      deviceInfo: 'macOS Client',
      status: 'ACTIVE',
      createdAt: '2026-11-14T00:00:00Z',
      lastActivityAt: '2026-11-14T01:00:00Z',
    },
  ];

  beforeEach(() => {
    vi.clearAllMocks();
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: { id: 1, email: 'admin@platform.com', role: 'ADMIN' },
    });

    securityApi.getSecurityOverview.mockResolvedValue({ data: mockOverview });
    securityApi.getThreats.mockResolvedValue({ data: mockThreats });
    securityApi.getIpRules.mockResolvedValue({ data: mockIpRules });
    securityApi.getWafStats.mockResolvedValue({ data: mockWafStats });
    securityApi.getMySessions.mockResolvedValue({ data: mockSessions });
  });

  it('renders header, posture statistics, and zero-trust controls', async () => {
    render(<SecurityOperations />);

    await waitFor(() => {
      expect(screen.getByText('Security Operations & Zero-Trust')).not.toBeNull();
      expect(screen.getByText('Active Threat Indicators')).not.toBeNull();
      expect(screen.getByText('Blocked Requests')).not.toBeNull();
      expect(screen.getByText('WAF Interceptions')).not.toBeNull();
    });

    expect(screen.getByText('88.5%')).not.toBeNull();
  });

  it('navigates to Threat Intelligence tab and shows threat table', async () => {
    render(<SecurityOperations />);

    await waitFor(() => {
      expect(screen.getByText('Threat Intelligence')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Threat Intelligence'));

    await waitFor(() => {
      expect(screen.getByText('Active Threat Indicators Feed')).not.toBeNull();
      expect(screen.getByText('198.51.100.44')).not.toBeNull();
      expect(screen.getByText('Distributed brute force source')).not.toBeNull();
    });
  });

  it('navigates to Access & Sessions tab and displays active devices and MFA card', async () => {
    render(<SecurityOperations />);

    await waitFor(() => {
      expect(screen.getByText('Access & Sessions')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Access & Sessions'));

    await waitFor(() => {
      expect(screen.getByText('Two-Factor Authentication (RFC 6238 TOTP)')).not.toBeNull();
      expect(screen.getByText('Active Device Sessions')).not.toBeNull();
      expect(screen.getByText('198.51.100.12')).not.toBeNull();
      expect(screen.getByText('macOS Client')).not.toBeNull();
    });
  });

  it('navigates to Traffic & WAF tab and displays stats and IP rules', async () => {
    render(<SecurityOperations />);

    await waitFor(() => {
      expect(screen.getByText('Traffic & WAF')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Traffic & WAF'));

    await waitFor(() => {
      expect(screen.getByText('IP Access Rules (Allowlist & Denylist)')).not.toBeNull();
      expect(screen.getByText('203.0.113.0/24')).not.toBeNull();
      expect(screen.getByText('Abusive subnet')).not.toBeNull();
    });
  });

  it('navigates to Security Policies tab and shows zero-trust specs', async () => {
    render(<SecurityOperations />);

    await waitFor(() => {
      expect(screen.getByText('Security Policies')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Security Policies'));

    await waitFor(() => {
      expect(screen.getByText('Zero-Trust Policy Specifications')).not.toBeNull();
      expect(screen.getByText('Authentication & Token Rotation')).not.toBeNull();
      expect(screen.getByText('SSRF & Boundary Protection')).not.toBeNull();
    });
  });

  it('executes threat mitigation action successfully', async () => {
    securityApi.executeMitigation.mockResolvedValue({
      data: { status: 'SUCCESS', message: 'Successfully banned IP 198.51.100.44 for 15 minutes.' },
    });

    render(<SecurityOperations />);

    await waitFor(() => {
      expect(screen.getByText('Mitigate Threat')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Mitigate Threat'));

    await waitFor(() => {
      expect(screen.getByText('Execute Security Mitigation')).not.toBeNull();
    });

    fireEvent.change(screen.getByPlaceholderText('e.g. 198.51.100.99'), {
      target: { value: '198.51.100.44' },
    });

    fireEvent.click(screen.getByText('Execute Action'));

    await waitFor(() => {
      expect(securityApi.executeMitigation).toHaveBeenCalled();
    });
  });
});

