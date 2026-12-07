import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import EnterpriseIam from '../pages/EnterpriseIam';
import * as AuthContext from '../context/AuthContext';
import apiClient from '../api/client';

vi.mock('../api/client', () => ({
  default: {
    get: vi.fn(),
    put: vi.fn(),
    post: vi.fn(),
    delete: vi.fn(),
  },
}));

describe('EnterpriseIam Component Tests', () => {
  const mockUser = { id: 1, email: 'admin@acmecorp.com', role: 'ADMIN', tenantId: 10 };

  const defaultSso = {
    id: 1,
    tenantId: 10,
    protocol: 'SAML2',
    corporateEmailDomain: 'acmecorp.com',
    displayName: 'Acme Corp Okta SSO',
    enabled: true,
    jitProvisioningEnabled: true,
    entityId: 'https://idp.acme.corp',
    ssoUrl: 'https://idp.acme.corp/sso',
  };

  const defaultTokens = [
    {
      id: 1,
      tenantId: 10,
      name: 'Okta SCIM Integration',
      tokenPrefix: 'scim_live_12345678',
      active: true,
      createdAt: '2026-11-20T10:00:00Z',
      lastUsedAt: '2026-11-24T08:00:00Z',
    },
  ];

  const defaultRoles = [
    {
      id: 1,
      tenantId: 10,
      name: 'SRE Lead',
      description: 'Can manage canaries and view telemetry',
      permissions: ['canary:deploy', 'finops:read', 'websites:read'],
    },
  ];

  beforeEach(() => {
    vi.clearAllMocks();
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({ user: mockUser });

    apiClient.get.mockImplementation((url) => {
      if (url.includes('sso-config')) {
        return Promise.resolve({ data: defaultSso });
      }
      if (url.includes('scim-tokens')) {
        return Promise.resolve({ data: defaultTokens });
      }
      if (url.includes('custom-roles')) {
        return Promise.resolve({ data: defaultRoles });
      }
      return Promise.resolve({ data: [] });
    });
  });

  it('renders Enterprise IAM header, metric cards, and default SSO tab', async () => {
    render(<EnterpriseIam />);

    expect(screen.getByText(/Enterprise IAM, SSO & Custom RBAC/i)).not.toBeNull();
    expect(screen.getByText(/IdP Federation/i)).not.toBeNull();
    expect(screen.getByText(/SCIM Provisioning/i)).not.toBeNull();
    expect(screen.getAllByText(/Custom Roles/i).length).toBeGreaterThan(0);

    await waitFor(() => {
      expect(screen.getByDisplayValue('acmecorp.com')).not.toBeNull();
      expect(screen.getByDisplayValue('Acme Corp Okta SSO')).not.toBeNull();
    });
  });

  it('switches to SCIM tab and displays active tokens and generate modal', async () => {
    render(<EnterpriseIam />);

    const scimTabBtn = screen.getByRole('button', { name: /SCIM 2\.0 Provisioning/i });
    fireEvent.click(scimTabBtn);

    await waitFor(() => {
      expect(screen.getByText(/SCIM 2\.0 Inbound Provisioning/i)).not.toBeNull();
      expect(screen.getByText(/Okta SCIM Integration/i)).not.toBeNull();
      expect(screen.getByText(/scim_live_12345678\.\.\./i)).not.toBeNull();
    });

    const genTokenBtn = screen.getByRole('button', { name: /Generate SCIM Bearer Token/i });
    fireEvent.click(genTokenBtn);

    expect(screen.getByText(/Create SCIM 2\.0 Bearer Token/i)).not.toBeNull();
  });

  it('switches to Custom RBAC tab and displays existing custom roles', async () => {
    render(<EnterpriseIam />);

    const rbacTabBtn = screen.getByRole('button', { name: /Custom RBAC & Scopes/i });
    fireEvent.click(rbacTabBtn);

    await waitFor(() => {
      expect(screen.getByText(/Tenant Custom Roles & Scopes/i)).not.toBeNull();
      expect(screen.getByText(/SRE Lead/i)).not.toBeNull();
      expect(screen.getByText(/canary:deploy/i)).not.toBeNull();
      expect(screen.getByText(/finops:read/i)).not.toBeNull();
    });

    const createRoleBtn = screen.getByRole('button', { name: /Create Custom Role/i });
    fireEvent.click(createRoleBtn);

    expect(screen.getByText(/Create New Custom Role/i)).not.toBeNull();
    expect(screen.getByText(/Permission Scopes Checklist/i)).not.toBeNull();
  });

  it('submits updated SSO configuration via apiClient.put', async () => {
    apiClient.put.mockResolvedValueOnce({
      data: { ...defaultSso, corporateEmailDomain: 'enterprise.com' },
    });

    render(<EnterpriseIam />);

    await waitFor(() => {
      expect(screen.getByDisplayValue('acmecorp.com')).not.toBeNull();
    });

    const domainInput = screen.getByDisplayValue('acmecorp.com');
    fireEvent.change(domainInput, { target: { value: 'enterprise.com' } });

    const saveBtn = screen.getByRole('button', { name: /Save SSO Configuration/i });
    fireEvent.click(saveBtn);

    await waitFor(() => {
      expect(apiClient.put).toHaveBeenCalledWith(
        '/tenants/10/iam/sso-config',
        expect.objectContaining({ corporateEmailDomain: 'enterprise.com' })
      );
    });
  });
});
