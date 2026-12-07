import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import StreamingProtocols from '../pages/StreamingProtocols';
import * as AuthContext from '../context/AuthContext';
import apiClient from '../api/client';

vi.mock('../api/client', () => ({
  default: {
    get: vi.fn(),
    put: vi.fn(),
  },
}));

describe('StreamingProtocols Component', () => {
  const mockUserAdmin = { id: 1, email: 'admin@smartlb.ai', role: 'ADMIN' };
  const mockUserCustomer = { id: 2, email: 'cust@acme.com', role: 'CUSTOMER' };
  const mockUserViewer = { id: 3, email: 'viewer@acme.com', role: 'USER' };

  const defaultStats = {
    activeWebSocketTunnels: 18,
    activeSseStreams: 12,
    activeGrpcStreams: 5,
    totalActiveStreams: 35,
    totalBytesUpstream: 4892010,
    totalBytesDownstream: 24901520,
    protocolUpgradeRejections: 2,
    activeStreamsByBackend: {
      'backend-primary-us': 20,
      'backend-replica-eu': 15,
    },
  };

  const defaultConfig = {
    allowWebSockets: true,
    allowSseStreaming: true,
    allowGrpcHttp2: true,
    maxConcurrentStreamsPerTenant: 1000,
    streamIdleTimeoutSeconds: 300,
  };

  beforeEach(() => {
    vi.clearAllMocks();
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({ user: mockUserAdmin });
    apiClient.get.mockImplementation((url) => {
      if (url.includes('stats')) {
        return Promise.resolve({ data: defaultStats });
      }
      return Promise.resolve({ data: defaultConfig });
    });
  });

  it('renders streaming header, telemetry metrics, and protocol toggles', async () => {
    render(<StreamingProtocols />);

    expect(screen.getByText(/WebSockets, SSE & gRPC \/ HTTP\/2 Streaming Gateway/i)).not.toBeNull();
    expect(screen.getByText(/Per-Website Protocol Policy & Upgrades/i)).not.toBeNull();
    expect(screen.getByText(/Interactive Stream Connection Probe/i)).not.toBeNull();

    await waitFor(() => {
      expect(screen.getByText(/18 active/i)).not.toBeNull();
      expect(screen.getByText(/12 active/i)).not.toBeNull();
      expect(screen.getByText(/5 active/i)).not.toBeNull();
    });
  });

  it('allows ADMIN to toggle protocol settings and submits update', async () => {
    apiClient.put.mockResolvedValueOnce({
      data: {
        ...defaultConfig,
        allowGrpcHttp2: false,
      },
    });

    render(<StreamingProtocols />);

    const grpcToggle = screen.getByTestId('toggle-grpc');
    expect(grpcToggle.checked).toBe(true);
    fireEvent.click(grpcToggle);

    const saveBtn = screen.getByTestId('save-protocol-config-btn');
    fireEvent.click(saveBtn);

    await waitFor(() => {
      expect(apiClient.put).toHaveBeenCalledWith(
        expect.stringContaining('/protocols/config'),
        expect.objectContaining({ allowGrpcHttp2: false })
      );
      expect(screen.getByText(/Streaming protocol configuration successfully saved!/i)).not.toBeNull();
    });
  });

  it('runs interactive connection health probe and renders probe result card', async () => {
    render(<StreamingProtocols />);

    const probeBtn = screen.getByTestId('probe-btn');
    fireEvent.click(probeBtn);

    await waitFor(
      () => {
        const resultCard = screen.getByTestId('probe-result-card');
        expect(resultCard).not.toBeNull();
        expect(screen.getByText(/Stream Handshake Succeeded/i)).not.toBeNull();
        expect(screen.getByText(/VERIFIED ACTIVE/i)).not.toBeNull();
      },
      { timeout: 1000 }
    );
  });

  it('disables protocol toggles and save button for USER role', async () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({ user: mockUserViewer });

    render(<StreamingProtocols />);

    const wsToggle = screen.getByTestId('toggle-websocket');
    expect(wsToggle.disabled).toBe(true);

    const saveBtn = screen.getByTestId('save-protocol-config-btn');
    expect(saveBtn.disabled).toBe(true);
  });
});
