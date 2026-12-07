import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import AiOpsCommandCenter from '../pages/AiOpsCommandCenter';
import * as AuthContext from '../context/AuthContext';
import aiOpsApi from '../api/aiOpsApi';

vi.mock('../api/aiOpsApi');

describe('AiOpsCommandCenter Component', () => {
  const mockPolicy = {
    tenantId: 1,
    mode: 'APPROVAL_REQUIRED',
    cooldownSeconds: 300,
    maxBlastRadiusPct: 25,
    autoRollbackOnFailure: true,
  };

  const mockIncidents = [
    {
      incidentId: 'INC-AIOPS-TEST1',
      tenantId: 1,
      title: 'Upstream Pool Degradation on shop.acme.com',
      severity: 'CRITICAL',
      status: 'PENDING_APPROVAL',
      autonomyMode: 'APPROVAL_REQUIRED',
      hypothesis: {
        hypothesisId: 'HYP-001',
        title: 'Upstream Pool Degradation on shop.acme.com',
        summary: 'Sub-optimal backend pool health causing elevated P99 latency.',
        confidenceScore: 0.94,
        certaintyLevel: 'CONFIRMED_EVIDENCE',
        correlatedDomains: ['BACKEND_HEALTH', 'DISTRIBUTED_TRACE'],
        recommendedPlaybook: 'UPSTREAM_POOL_DEGRADATION',
        blastRadius: '1 backend node',
      },
      executionTimeline: [
        {
          timestamp: '2026-11-24T12:00:00Z',
          stage: 'DIAGNOSED',
          message: 'Correlated root cause hypothesis',
          traceId: '00-trace123',
        },
      ],
      createdAt: '2026-11-24T12:00:00Z',
    },
  ];

  beforeEach(() => {
    vi.clearAllMocks();

    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      currentTenant: { id: 1, name: 'Acme Corp' },
      user: { id: 10, role: 'ADMIN', email: 'admin@acme.com' },
    });

    aiOpsApi.getIncidents.mockResolvedValue({ data: mockIncidents });
    aiOpsApi.getAutonomyPolicy.mockResolvedValue({ data: mockPolicy });
    aiOpsApi.updateAutonomyPolicy.mockResolvedValue({ data: { ...mockPolicy, mode: 'AUTONOMOUS_BOUNDED' } });
    aiOpsApi.diagnose.mockResolvedValue({ data: mockIncidents });
    aiOpsApi.simulate.mockResolvedValue({ data: mockIncidents[0] });
    aiOpsApi.remediate.mockResolvedValue({
      data: {
        incidentId: 'INC-AIOPS-TEST1',
        playbook: 'UPSTREAM_POOL_DEGRADATION',
        status: 'RESOLVED',
        message: 'Remediation executed and verified successfully.',
      },
    });
  });

  it('renders command center header, autonomy mode, and correlated incident card', async () => {
    render(<AiOpsCommandCenter />);

    await waitFor(() => {
      expect(screen.getByText('AIOps Autonomous Self-Healing Command Center')).toBeDefined();
      expect(screen.getByText('Control Plane Autonomy Mode')).toBeDefined();
      expect(screen.getByText('Upstream Pool Degradation on shop.acme.com')).toBeDefined();
      expect(screen.getByText('INC-AIOPS-TEST1')).toBeDefined();
      expect(screen.getByText('PENDING_APPROVAL')).toBeDefined();
    });

    expect(screen.getByText('CONFIRMED_EVIDENCE (94%)')).toBeDefined();
    expect(screen.getByText('BACKEND_HEALTH')).toBeDefined();
    expect(screen.getByText('DISTRIBUTED_TRACE')).toBeDefined();
  });

  it('switches autonomy mode and saves updated policy', async () => {
    render(<AiOpsCommandCenter />);

    await waitFor(() => {
      expect(screen.getByText('Control Plane Autonomy Mode')).toBeDefined();
    });

    const autonomousBtn = screen.getByText('AUTONOMOUS BOUNDED');
    fireEvent.click(autonomousBtn);

    await waitFor(() => {
      expect(aiOpsApi.updateAutonomyPolicy).toHaveBeenCalledWith(1, expect.objectContaining({ mode: 'AUTONOMOUS_BOUNDED' }));
    });
  });

  it('triggers on-demand multi-signal diagnosis scan', async () => {
    render(<AiOpsCommandCenter />);

    await waitFor(() => {
      expect(screen.getByText('Trigger Diagnosis')).toBeDefined();
    });

    const scanBtn = screen.getByText('Trigger Diagnosis');
    fireEvent.click(scanBtn);

    await waitFor(() => {
      expect(aiOpsApi.diagnose).toHaveBeenCalledWith(1);
    });
  });

  it('approves and executes closed-loop remediation playbook', async () => {
    render(<AiOpsCommandCenter />);

    await waitFor(() => {
      expect(screen.getByText('Approve & Execute Playbook')).toBeDefined();
    });

    const approveBtn = screen.getByText('Approve & Execute Playbook');
    fireEvent.click(approveBtn);

    await waitFor(() => {
      expect(aiOpsApi.remediate).toHaveBeenCalledWith(1, expect.objectContaining({
        incidentId: 'INC-AIOPS-TEST1',
        approvedBy: 'admin@acme.com',
      }));
    });
  });
});
