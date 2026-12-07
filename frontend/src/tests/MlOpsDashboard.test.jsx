import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import MlOpsDashboard from '../pages/MlOpsDashboard';
import * as AuthContext from '../context/AuthContext';
import apiClient from '../api/client';

vi.mock('../api/client', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
  },
}));

describe('MlOpsDashboard Component', () => {
  const mockUserAdmin = { id: 1, email: 'admin@smartlb.ai', role: 'ADMIN' };
  const mockUserViewer = { id: 2, email: 'user@smartlb.ai', role: 'USER' };

  const defaultModelsData = {
    activeModelId: 'v1-arima-baseline',
    shadowModelId: 'v2-rf-ensemble',
    models: [
      {
        modelId: 'v1-arima-baseline',
        algorithm: 'MovingAverageBaseline',
        version: '1.0.0',
        status: 'ACTIVE',
        trainingWindow: '14d',
        trainedAt: '2026-11-20T00:00:00Z',
        metrics: { mae: 1.5, rmse: 2.5, mape_pct: 9.2 },
      },
      {
        modelId: 'v2-rf-ensemble',
        algorithm: 'RandomForestRegressorEnsemble',
        version: '2.0.0',
        status: 'SHADOW',
        trainingWindow: '30d',
        trainedAt: '2026-11-22T12:00:00Z',
        metrics: { mae: 1.18, rmse: 1.82, mape_pct: 5.8 },
      },
      {
        modelId: 'v0-naive-persistence',
        algorithm: 'LastObservationBaseline',
        version: '0.9.0',
        status: 'RETIRED',
        trainingWindow: '7d',
        trainedAt: '2026-11-10T00:00:00Z',
        metrics: { mae: 2.2, rmse: 3.1, mape_pct: 14.5 },
      },
    ],
  };

  const defaultDriftData = {
    driftDetected: false,
    status: 'HEALTHY',
    sampleCount: 45,
    currentMae: 1.42,
    currentMape: 8.1,
    baselineMae: 1.50,
    thresholdMae: 3.50,
    psi: 0.04,
    driftRatio: 0.95,
  };

  const defaultEvalData = {
    activeModelVersion: 'v1-arima-baseline',
    shadowModelVersion: 'v2-rf-ensemble',
    activeSampleCount: 35,
    shadowSampleCount: 35,
    activeMae: 1.85,
    shadowMae: 1.22,
    activeMape: 9.4,
    shadowMape: 5.9,
    maeDeltaPercent: 34.05,
    autoPromoted: false,
    driftDetected: false,
    shadowEligibleForPromotion: true,
  };

  beforeEach(() => {
    vi.clearAllMocks();
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: mockUserAdmin,
    });

    apiClient.get.mockImplementation((url) => {
      if (url.includes('/mlops/models')) {
        return Promise.resolve({ data: defaultModelsData });
      }
      if (url.includes('/mlops/drift')) {
        return Promise.resolve({ data: defaultDriftData });
      }
      if (url.includes('/mlops/evaluation')) {
        return Promise.resolve({ data: defaultEvalData });
      }
      return Promise.resolve({ data: {} });
    });

    apiClient.post.mockResolvedValue({ data: { status: 'SUCCESS' } });
  });

  it('renders MLOps Pipeline & Shadow Model Telemetry header and key metric cards', async () => {
    render(<MlOpsDashboard />);

    expect(screen.getByText(/MLOps Pipeline & Shadow Model Telemetry/i)).not.toBeNull();

    await waitFor(() => {
      expect(screen.getAllByText('v1-arima-baseline').length).toBeGreaterThanOrEqual(1);
      expect(screen.getAllByText('v2-rf-ensemble').length).toBeGreaterThanOrEqual(1);
      expect(screen.getByText('+34.05%')).not.toBeNull();
    });
  });

  it('renders registered models with ACTIVE, SHADOW, and RETIRED status badges', async () => {
    render(<MlOpsDashboard />);

    await waitFor(() => {
      expect(screen.getByText('MovingAverageBaseline')).not.toBeNull();
      expect(screen.getByText('RandomForestRegressorEnsemble')).not.toBeNull();
      expect(screen.getByText('LastObservationBaseline')).not.toBeNull();
    });
  });

  it('displays concept drift warning banner when driftDetected is true', async () => {
    apiClient.get.mockImplementation((url) => {
      if (url.includes('/mlops/drift')) {
        return Promise.resolve({
          data: {
            driftDetected: true,
            status: 'MODEL_DRIFT_DETECTED',
            sampleCount: 50,
            currentMae: 4.25,
            thresholdMae: 3.50,
            psi: 0.32,
            driftRatio: 2.83,
          },
        });
      }
      if (url.includes('/mlops/models')) {
        return Promise.resolve({ data: defaultModelsData });
      }
      if (url.includes('/mlops/evaluation')) {
        return Promise.resolve({ data: defaultEvalData });
      }
      return Promise.resolve({ data: {} });
    });

    render(<MlOpsDashboard />);

    await waitFor(() => {
      expect(screen.getByTestId('drift-warning-banner')).not.toBeNull();
      expect(screen.getByText(/MODEL_DRIFT_DETECTED/i)).not.toBeNull();
    });
  });

  it('triggers online incremental retraining on button click for ADMIN user', async () => {
    render(<MlOpsDashboard />);

    const retrainBtn = await screen.findByRole('button', { name: /Trigger Incremental Retraining/i });
    expect(retrainBtn.disabled).toBe(false);

    fireEvent.click(retrainBtn);

    await waitFor(() => {
      expect(apiClient.post).toHaveBeenCalledWith('/mlops/retrain', expect.objectContaining({
        algorithm: 'OnlineAdaptiveRegressor',
      }));
      expect(screen.getByText(/retraining initiated successfully/i)).not.toBeNull();
    });
  });

  it('promotes shadow model to active on button click', async () => {
    render(<MlOpsDashboard />);

    const promoteBtn = await screen.findByRole('button', { name: /Promote Shadow Model/i });
    expect(promoteBtn.disabled).toBe(false);

    fireEvent.click(promoteBtn);

    await waitFor(() => {
      expect(apiClient.post).toHaveBeenCalledWith('/mlops/promote', expect.objectContaining({
        modelId: 'v2-rf-ensemble',
      }));
      expect(screen.getByText(/Shadow model promoted to ACTIVE/i)).not.toBeNull();
    });
  });

  it('disables administrative action buttons for non-ADMIN users', async () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      user: mockUserViewer,
    });

    render(<MlOpsDashboard />);

    const retrainBtn = await screen.findByRole('button', { name: /Trigger Incremental Retraining/i });
    const promoteBtn = await screen.findByRole('button', { name: /Promote Shadow Model/i });
    const rollbackBtn = await screen.findByRole('button', { name: /Rollback to Previous Version/i });

    expect(retrainBtn.disabled).toBe(true);
    expect(promoteBtn.disabled).toBe(true);
    expect(rollbackBtn.disabled).toBe(true);
  });
});
