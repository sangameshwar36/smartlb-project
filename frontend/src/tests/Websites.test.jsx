import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import Websites from '../pages/Websites';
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

const unverifiedSite = {
  id: 5,
  tenantId: 1,
  name: 'Squatter',
  domain: 'google.com',
  description: null,
  status: 'ACTIVE',
  serverCount: 0,
  routingStrategy: 'ROUND_ROBIN',
  domainVerified: false,
  verificationRecordName: '_smartlb-challenge.google.com',
  verificationToken: 'smartlb-domain-verify=abc123',
};

const verifiedSite = {
  ...unverifiedSite,
  id: 6,
  name: 'Local Demo',
  domain: 'demo.local',
  domainVerified: true,
  verificationRecordName: null,
  verificationToken: null,
};

const renderPage = () =>
  render(
    <MemoryRouter>
      <Websites />
    </MemoryRouter>
  );

describe('Websites domain ownership verification', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: { id: 1, email: 'owner@acme.com', role: 'CUSTOMER' },
      activeTenant: { id: 1, name: 'Acme Corp', slug: 'acme' },
    });
    apiClient.get.mockResolvedValue({
      data: { content: [unverifiedSite, verifiedSite], page: 0, totalPages: 1 },
    });
  });

  it('flags only unverified domains', async () => {
    renderPage();
    await waitFor(() => expect(screen.getByText('google.com')).not.toBeNull());
    expect(screen.getAllByText('Unverified')).toHaveLength(1);
  });

  it('shows DNS instructions and keeps the domain pending when the TXT record is missing', async () => {
    apiClient.post.mockResolvedValueOnce({
      data: {
        websiteId: 5,
        domain: 'google.com',
        verified: false,
        verificationRecordName: '_smartlb-challenge.google.com',
        verificationToken: 'smartlb-domain-verify=abc123',
        message: 'TXT record not found yet.',
      },
    });

    renderPage();
    await waitFor(() => expect(screen.getByText('Unverified')).not.toBeNull());
    fireEvent.click(screen.getByText('Unverified'));

    expect(screen.getByTestId('verify-record-name').textContent).toBe('_smartlb-challenge.google.com');
    expect(screen.getByTestId('verify-token').textContent).toBe('smartlb-domain-verify=abc123');

    fireEvent.click(screen.getByText('Check DNS & Verify'));

    await waitFor(() => expect(screen.getByText('TXT record not found yet.')).not.toBeNull());
    expect(apiClient.post).toHaveBeenCalledWith('/tenants/1/websites/5/verify-domain');
  });

  it('closes the dialog and reports success once DNS matches', async () => {
    apiClient.post.mockResolvedValueOnce({
      data: { websiteId: 5, domain: 'google.com', verified: true, message: 'ok' },
    });

    renderPage();
    await waitFor(() => expect(screen.getByText('Unverified')).not.toBeNull());
    fireEvent.click(screen.getByText('Unverified'));
    fireEvent.click(screen.getByText('Check DNS & Verify'));

    await waitFor(() => expect(screen.getByText(/Domain google.com verified/)).not.toBeNull());
    expect(screen.queryByText('Check DNS & Verify')).toBeNull();
  });
});
