import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import Anomalies from '../pages/Anomalies';
import * as AuthContext from '../context/AuthContext';
import apiClient from '../api/client';

describe('Anomalies Page Component', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('renders anomaly and self-healing dashboard structure', async () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      activeTenant: { id: 1, name: 'Acme Corp' },
    });

    vi.spyOn(apiClient, 'get').mockImplementation((url) => {
      if (url.includes('/websites?size=100')) {
        return Promise.resolve({
          data: {
            content: [{ id: 1, name: 'Main Store', domain: 'store.example.com' }],
          },
        });
      }
      if (url.includes('/anomalies/overview')) {
        return Promise.resolve({
          data: {
            totalAnomalies: 5,
            criticalCount: 1,
            highCount: 1,
            mediumCount: 2,
            lowCount: 1,
            openIncidents: 1,
            activeModelVersion: 'isolation-forest-1.0.0',
            mlServiceHealthy: true,
          },
        });
      }
      if (url.includes('/circuit-breakers')) {
        return Promise.resolve({
          data: [
            {
              backendId: 10,
              name: 'srv-1',
              host: '10.0.0.1',
              port: 8080,
              state: 'CLOSED',
              activeRequests: 2,
            },
          ],
        });
      }
      if (url.includes('/incidents')) {
        return Promise.resolve({
          data: { content: [] },
        });
      }
      if (url.includes('/anomalies')) {
        return Promise.resolve({
          data: { content: [] },
        });
      }
      if (url.includes('/recovery/history')) {
        return Promise.resolve({
          data: { content: [] },
        });
      }
      return Promise.reject(new Error('Unknown url: ' + url));
    });

    render(<Anomalies />);

    expect(screen.getByText('AI Anomaly Detection & Self-Healing')).not.toBeNull();
    expect(screen.getByText('Backend Circuit Breaker Status')).not.toBeNull();
    expect(screen.getByText('Incidents & Escalations')).not.toBeNull();

    await waitFor(() => {
      expect(screen.getByText('srv-1')).not.toBeNull();
      expect(screen.getByText('CLOSED (HEALTHY)')).not.toBeNull();
    });
  });
});
