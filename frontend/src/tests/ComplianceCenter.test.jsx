import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import ComplianceCenter from '../pages/ComplianceCenter';
import * as AuthContext from '../context/AuthContext';
import complianceApi from '../api/complianceApi';

vi.mock('../api/complianceApi');

describe('ComplianceCenter Component', () => {
  const mockPosture = {
    tenantId: 1,
    overallScorePct: 92.3,
    totalControlsCount: 13,
    passingControlsCount: 12,
    warningControlsCount: 1,
    failingControlsCount: 0,
    frameworkBreakdown: {
      SOC2_TYPE_II: 100.0,
      ISO_27001: 100.0,
      PCI_DSS_V4: 75.0,
    },
    auditChainStatus: {
      verified: true,
      blockCount: 42,
      lastHash: 'a1b2c3d4e5f6',
    },
    evaluatedAt: '2026-11-24T12:00:00Z',
  };

  const mockControls = [
    {
      controlId: 'SOC2-CC6.1',
      framework: 'SOC2_TYPE_II',
      title: 'Tenant Access & RBAC Enforcement',
      status: 'PASS',
      evidence: 'AccessValidator configured',
      remediation: 'None required',
    },
    {
      controlId: 'PCI-REQ-1.2',
      framework: 'PCI_DSS_V4',
      title: 'TLS Termination & Cipher Hardening',
      status: 'WARN',
      evidence: 'Plaintext upstream detected',
      remediation: 'Configure HTTPS backend targets',
    },
  ];

  const mockGuardrails = {
    requireTls13: true,
    blockPlaintextHttpUpstreamsInPciMode: false,
    requireRateLimitRule: true,
    requireAuditRetention90Days: true,
  };

  beforeEach(() => {
    vi.clearAllMocks();

    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      currentTenant: { id: 1, name: 'Acme Corp' },
      user: { id: 10, role: 'ADMIN' },
    });

    complianceApi.getPostureSummary.mockResolvedValue({ data: mockPosture });
    complianceApi.getControls.mockResolvedValue({ data: mockControls });
    complianceApi.getGuardrails.mockResolvedValue({ data: mockGuardrails });
    complianceApi.updateGuardrails.mockResolvedValue({ data: { status: 'SUCCESS' } });
  });

  it('renders posture score gauge and framework breakdown cards', async () => {
    render(<ComplianceCenter />);

    await waitFor(() => {
      expect(screen.getByText('Automated Compliance Engine & Policy-as-Code')).toBeDefined();
      expect(screen.getByText('92.3%')).toBeDefined();
      expect(screen.getByText('COMPLIANT')).toBeDefined();
      expect(screen.getAllByText('SOC 2 Type II').length).toBeGreaterThan(0);
      expect(screen.getAllByText('ISO/IEC 27001:2022').length).toBeGreaterThan(0);
      expect(screen.getAllByText('PCI-DSS v4.0').length).toBeGreaterThan(0);
    });

    expect(screen.getByText('SOC2-CC6.1')).toBeDefined();
    expect(screen.getByText('PCI-REQ-1.2')).toBeDefined();
    expect(screen.getByText('PASS')).toBeDefined();
    expect(screen.getByText('WARN')).toBeDefined();
  });

  it('filters controls by framework tabs', async () => {
    render(<ComplianceCenter />);

    await waitFor(() => {
      expect(screen.getByText('SOC2-CC6.1')).toBeDefined();
    });

    const pciButtons = screen.getAllByText('PCI-DSS v4.0');
    // Tab button is the one with tagName BUTTON
    const pciTab = pciButtons.find((el) => el.tagName === 'BUTTON') || pciButtons[0];
    fireEvent.click(pciTab);

    await waitFor(() => {
      expect(complianceApi.getControls).toHaveBeenCalledWith(1, 'PCI_DSS_V4');
    });
  });

  it('toggles policy-as-code guardrails and saves configuration', async () => {
    render(<ComplianceCenter />);

    await waitFor(() => {
      expect(screen.getByText('Policy-as-Code IaC Enforcement Guardrails')).toBeDefined();
    });

    const saveBtn = screen.getByText('Save Guardrails');
    fireEvent.click(saveBtn);

    await waitFor(() => {
      expect(complianceApi.updateGuardrails).toHaveBeenCalledWith(1, expect.any(Object));
      expect(screen.getByText('Compliance guardrails saved successfully!')).toBeDefined();
    });
  });

  it('exports signed audit evidence bundle with digital signature', async () => {
    complianceApi.exportEvidenceBundle.mockResolvedValue({
      data: {
        bundleId: 'EVD-TEST-999',
        digitalSignature: 'sig-abc123456789',
        overallScorePct: 92.3,
        controlsCount: 13,
      },
    });

    // Mock URL.createObjectURL and revokeObjectURL
    window.URL.createObjectURL = vi.fn(() => 'blob:mock');
    window.URL.revokeObjectURL = vi.fn();

    render(<ComplianceCenter />);

    const exportBtn = screen.getByText('Export Signed Evidence Bundle');
    fireEvent.click(exportBtn);

    await waitFor(() => {
      expect(complianceApi.exportEvidenceBundle).toHaveBeenCalledWith(1);
      expect(screen.getByText(/Evidence Bundle Signed & Exported: EVD-TEST-999/)).toBeDefined();
    });
  });
});
