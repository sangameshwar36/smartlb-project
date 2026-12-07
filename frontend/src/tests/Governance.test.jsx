import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import Governance from '../pages/Governance';
import * as AuthContext from '../context/AuthContext';
import governanceApi from '../api/governanceApi';

vi.mock('../api/governanceApi');

describe('Governance Page Component', () => {
  beforeEach(() => {
    vi.clearAllMocks();

    governanceApi.getOverview.mockResolvedValue({
      data: {
        totalAuditEvents: 142,
        unresolvedSecurityEvents: 2,
        openIncidentsCount: 1,
        pendingAccessReviewsCount: 4,
        pendingApprovalsCount: 3,
        totalComplianceControls: 5,
        validEvidenceCount: 5,
        activePoliciesCount: 3,
      },
    });

    governanceApi.getAuditLogs.mockResolvedValue({
      data: {
        content: [
          {
            id: 1,
            eventId: 'AUD-TEST-100',
            timestamp: '2026-11-13T10:00:00Z',
            category: 'AUTHENTICATION',
            action: 'AUTH_LOGIN_SUCCESS',
            actorEmail: 'admin@smartlb.ai',
            actorRole: 'ROLE_ADMIN',
            resourceType: 'Auth',
            resourceId: '1',
            status: 'SUCCESS',
          },
        ],
      },
    });

    governanceApi.getSecurityEvents.mockResolvedValue({
      data: {
        content: [
          {
            id: 10,
            timestamp: '2026-11-13T10:05:00Z',
            eventType: 'FAILED_LOGIN_SPIKE',
            severity: 'HIGH',
            actorEmail: 'attacker@evil.com',
            sourceIp: '198.51.100.1',
            details: '5 failed logins in 5 minutes',
            resolved: false,
          },
        ],
      },
    });

    governanceApi.getIncidents.mockResolvedValue({
      data: {
        content: [
          {
            id: 20,
            incidentNumber: 'SEC-202611-001',
            title: 'Brute Force Threat Contained',
            description: 'Failed login spike triggered automated firewall rule',
            severity: 'HIGH',
            status: 'OPEN',
            assignedInvestigator: 'sec-lead@smartlb.ai',
            createdAt: '2026-11-13T10:06:00Z',
          },
        ],
      },
    });

    governanceApi.getAccessReviews.mockResolvedValue({
      data: {
        content: [
          {
            id: 30,
            userEmail: 'devops@smartlb.ai',
            roleReviewed: 'ROLE_ADMIN',
            reviewDueDate: '2027-02-11T00:00:00Z',
            decision: 'PENDING',
          },
        ],
      },
    });

    governanceApi.getComplianceControls.mockResolvedValue({
      data: [
        {
          id: 1,
          controlCode: 'AC-1',
          title: 'Access Control Policy',
          category: 'Access Control',
          description: 'Multi-tenant role segregation and auth validation.',
        },
      ],
    });

    governanceApi.getComplianceEvidence.mockResolvedValue({
      data: [
        {
          id: 1,
          controlCode: 'AC-1',
          title: 'Quarterly Access Audit Evidence',
          evidenceType: 'SYSTEM_AUDIT_LOG',
          collectedBy: 'admin@smartlb.ai',
          storageReference: 's3://evidence/ac1.pdf',
          status: 'VALID',
        },
      ],
    });

    governanceApi.getPolicies.mockResolvedValue({
      data: [
        {
          id: 1,
          policyKey: 'AUTH_LOCKOUT_POLICY',
          name: 'Authentication Lockout Policy',
          category: 'AUTHENTICATION',
          version: 1,
          isActive: true,
        },
      ],
    });

    governanceApi.getApprovals.mockResolvedValue({
      data: {
        content: [
          {
            id: 40,
            requestType: 'PRIVILEGED_ROLE_ASSIGNMENT',
            targetResource: 'user:44',
            requestorEmail: 'admin1@smartlb.ai',
            reason: 'Elevating to SRE on-call',
            expiresAt: '2026-11-15T10:00:00Z',
            status: 'PENDING',
          },
        ],
      },
    });

    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: { email: 'admin@smartlb.ai', role: 'ADMIN' },
    });
  });

  it('renders governance dashboard with overview metrics and audit logs tab', async () => {
    render(<Governance />);

    await waitFor(() => {
      expect(screen.getByText('Enterprise Governance & Security')).not.toBeNull();
      expect(screen.getByText('AUD-TEST-100')).not.toBeNull();
      expect(screen.getByText('AUTH_LOGIN_SUCCESS')).not.toBeNull();
    });
  });

  it('switches to Security Threats tab and displays threat events', async () => {
    render(<Governance />);

    await waitFor(() => {
      expect(screen.getByText('Security Threats')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Security Threats'));

    await waitFor(() => {
      expect(screen.getByText('FAILED_LOGIN_SPIKE')).not.toBeNull();
      expect(screen.getByText('Resolve Threat')).not.toBeNull();
    });
  });

  it('switches to Access Reviews tab and displays pending reviews', async () => {
    render(<Governance />);

    await waitFor(() => {
      expect(screen.getByText('Access Reviews')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Access Reviews'));

    await waitFor(() => {
      expect(screen.getByText('devops@smartlb.ai')).not.toBeNull();
      expect(screen.getByText('Initiate Review Cycle')).not.toBeNull();
    });
  });

  it('switches to Two-Person Approvals tab and displays approval requests', async () => {
    render(<Governance />);

    await waitFor(() => {
      expect(screen.getByText('Two-Person Approvals')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Two-Person Approvals'));

    await waitFor(() => {
      expect(screen.getByText('PRIVILEGED_ROLE_ASSIGNMENT')).not.toBeNull();
      expect(screen.getByText('Approve')).not.toBeNull();
      expect(screen.getByText('Reject')).not.toBeNull();
    });
  });
});
