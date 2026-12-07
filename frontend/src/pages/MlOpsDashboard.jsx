import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import apiClient from '../api/client';
import {
  Brain,
  Cpu,
  Layers,
  GitPullRequest,
  CheckCircle2,
  AlertTriangle,
  RefreshCw,
  Play,
  RotateCcw,
  Zap,
  Activity,
  ShieldCheck,
  TrendingUp,
} from 'lucide-react';
import Alert from '../components/Alert';

const MlOpsDashboard = () => {
  const { user } = useAuth();
  const isAdmin = user?.role === 'ADMIN';

  const [loading, setLoading] = useState(false);
  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');

  // Model Registry State
  const [registry, setRegistry] = useState({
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
  });

  // Drift Telemetry State
  const [drift, setDrift] = useState({
    driftDetected: false,
    status: 'HEALTHY',
    sampleCount: 45,
    currentMae: 1.42,
    currentMape: 8.1,
    baselineMae: 1.50,
    thresholdMae: 3.50,
    psi: 0.04,
    driftRatio: 0.95,
  });

  // Live Evaluation State
  const [evaluation, setEvaluation] = useState({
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
  });

  const fetchData = async () => {
    setLoading(true);
    try {
      const [regRes, driftRes, evalRes] = await Promise.allSettled([
        apiClient.get('/mlops/models'),
        apiClient.get('/mlops/drift'),
        apiClient.get('/mlops/evaluation'),
      ]);

      if (regRes.status === 'fulfilled' && regRes.value?.data) {
        setRegistry(regRes.value.data);
      }
      if (driftRes.status === 'fulfilled' && driftRes.value?.data) {
        setDrift(driftRes.value.data);
      }
      if (evalRes.status === 'fulfilled' && evalRes.value?.data) {
        setEvaluation(evalRes.value.data);
      }
    } catch (err) {
      console.warn('Failed to fetch MLOps telemetry, using active state:', err);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchData();
  }, []);

  const handleRetrain = async () => {
    setActionSuccess('');
    setActionError('');
    try {
      const res = await apiClient.post('/mlops/retrain', {
        algorithm: 'OnlineAdaptiveRegressor',
        trainingWindow: 'sliding-buffer',
      });
      setActionSuccess('Online incremental retraining initiated successfully. Candidate model registered in SHADOW state.');
      fetchData();
    } catch (err) {
      setActionError(err.response?.data?.message || 'Failed to trigger model retraining');
    }
  };

  const handlePromote = async () => {
    setActionSuccess('');
    setActionError('');
    try {
      const res = await apiClient.post('/mlops/promote', {
        modelId: registry.shadowModelId || 'v2-rf-ensemble',
      });
      setActionSuccess('Shadow model promoted to ACTIVE production status with immutable audit logging.');
      fetchData();
    } catch (err) {
      setActionError(err.response?.data?.message || 'Failed to promote shadow model');
    }
  };

  const handleRollback = async () => {
    setActionSuccess('');
    setActionError('');
    try {
      const res = await apiClient.post('/mlops/rollback', {
        modelId: 'v1-arima-baseline',
      });
      setActionSuccess('Active model successfully rolled back to previous stable baseline.');
      fetchData();
    } catch (err) {
      setActionError(err.response?.data?.message || 'Failed to rollback model');
    }
  };

  const handleSimulateTelemetry = async () => {
    setActionSuccess('');
    setActionError('');
    try {
      await apiClient.post('/mlops/evaluate', {
        predicted: 12.0,
        actual: 12.5,
        target: 'SHADOW',
      });
      setActionSuccess('Synthetic telemetry observation ingested into sliding window evaluator.');
      fetchData();
    } catch (err) {
      setActionError(err.response?.data?.message || 'Failed to simulate telemetry');
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
      {/* Header */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '16px' }}>
        <div>
          <h1 style={{ fontSize: '1.75rem', fontWeight: 700, margin: 0, color: 'var(--text-primary)' }}>
            MLOps Pipeline & Shadow Model Telemetry
          </h1>
          <p style={{ margin: '4px 0 0', color: 'var(--text-muted)', fontSize: '0.9rem' }}>
            Multi-version model registry, Concept/Data drift tracking, and non-blocking shadow A/B evaluation
          </p>
        </div>
        <div style={{ display: 'flex', gap: '12px', alignItems: 'center' }}>
          <span
            style={{
              padding: '6px 12px',
              borderRadius: '20px',
              fontSize: '0.85rem',
              fontWeight: 600,
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
              backgroundColor: drift.driftDetected ? 'rgba(239, 68, 68, 0.15)' : 'rgba(34, 197, 94, 0.15)',
              color: drift.driftDetected ? '#ef4444' : '#22c55e',
            }}
          >
            {drift.driftDetected ? <AlertTriangle size={14} /> : <CheckCircle2 size={14} />}
            {drift.driftDetected ? 'Concept Drift Detected' : 'Models Healthy & In-Bounds'}
          </span>
          <button
            onClick={fetchData}
            disabled={loading}
            className="btn btn-secondary"
            style={{ display: 'flex', alignItems: 'center', gap: '6px', padding: '8px 14px' }}
          >
            <RefreshCw size={16} className={loading ? 'animate-spin' : ''} />
            Refresh
          </button>
        </div>
      </div>

      {/* Notifications */}
      {actionSuccess && <Alert type="success" message={actionSuccess} onClose={() => setActionSuccess('')} />}
      {actionError && <Alert type="danger" message={actionError} onClose={() => setActionError('')} />}

      {/* Drift Warning Banner */}
      {drift.driftDetected && (
        <div
          data-testid="drift-warning-banner"
          style={{
            padding: '16px 20px',
            borderRadius: 'var(--radius-md)',
            backgroundColor: 'rgba(239, 68, 68, 0.12)',
            border: '1px solid rgba(239, 68, 68, 0.3)',
            display: 'flex',
            alignItems: 'center',
            gap: '12px',
          }}
        >
          <AlertTriangle size={24} color="#ef4444" />
          <div style={{ flex: 1 }}>
            <div style={{ fontWeight: 600, color: '#ef4444' }}>MODEL_DRIFT_DETECTED: Live Prediction Error Exceeds Threshold</div>
            <div style={{ fontSize: '0.85rem', color: 'var(--text-secondary)' }}>
              Current sliding MAE ({drift.currentMae}) has surged beyond threshold ({drift.thresholdMae}). Automated retraining or shadow promotion is strongly advised.
            </div>
          </div>
          {isAdmin && (
            <button onClick={handleRetrain} className="btn btn-primary" style={{ padding: '6px 14px', fontSize: '0.85rem' }}>
              Retrain Now
            </button>
          )}
        </div>
      )}

      {/* 4 Metric Cards */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))', gap: '16px' }}>
        {/* Card 1: Active Model */}
        <div className="card" style={{ padding: '20px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
            <span style={{ fontSize: '0.85rem', color: 'var(--text-muted)', fontWeight: 600 }}>ACTIVE MODEL</span>
            <span style={{ padding: '2px 8px', borderRadius: '12px', fontSize: '0.75rem', backgroundColor: 'rgba(34, 197, 94, 0.15)', color: '#22c55e', fontWeight: 600 }}>
              PRODUCTION
            </span>
          </div>
          <div style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-primary)' }}>
            {registry.activeModelId}
          </div>
          <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Serving 100% of live proxy routing
          </div>
        </div>

        {/* Card 2: Shadow Model */}
        <div className="card" style={{ padding: '20px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
            <span style={{ fontSize: '0.85rem', color: 'var(--text-muted)', fontWeight: 600 }}>SHADOW MODEL</span>
            <span style={{ padding: '2px 8px', borderRadius: '12px', fontSize: '0.75rem', backgroundColor: 'rgba(59, 130, 246, 0.15)', color: '#3b82f6', fontWeight: 600 }}>
              ASYNC EVALUATION
            </span>
          </div>
          <div style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-primary)' }}>
            {registry.shadowModelId || 'None Registered'}
          </div>
          <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            {evaluation.shadowSampleCount} evaluated live samples (0ms latency impact)
          </div>
        </div>

        {/* Card 3: Accuracy Delta */}
        <div className="card" style={{ padding: '20px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
            <span style={{ fontSize: '0.85rem', color: 'var(--text-muted)', fontWeight: 600 }}>MAE IMPROVEMENT</span>
            <TrendingUp size={16} color="#22c55e" />
          </div>
          <div style={{ fontSize: '1.5rem', fontWeight: 700, color: evaluation.maeDeltaPercent > 0 ? '#22c55e' : 'var(--text-primary)' }}>
            +{evaluation.maeDeltaPercent}%
          </div>
          <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Active MAE: {evaluation.activeMae} vs Shadow MAE: {evaluation.shadowMae}
          </div>
        </div>

        {/* Card 4: Drift Status */}
        <div className="card" style={{ padding: '20px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
            <span style={{ fontSize: '0.85rem', color: 'var(--text-muted)', fontWeight: 600 }}>CONCEPT DRIFT (PSI)</span>
            <Activity size={16} color={drift.driftDetected ? '#ef4444' : '#22c55e'} />
          </div>
          <div style={{ fontSize: '1.5rem', fontWeight: 700, color: drift.driftDetected ? '#ef4444' : '#22c55e' }}>
            PSI: {drift.psi}
          </div>
          <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Sliding MAE: {drift.currentMae} (Threshold: {drift.thresholdMae})
          </div>
        </div>
      </div>

      {/* Real-time Shadow A/B Accuracy Comparison Card */}
      <div className="card" style={{ padding: '24px' }}>
        <h2 style={{ fontSize: '1.15rem', fontWeight: 600, margin: '0 0 16px', color: 'var(--text-primary)', display: 'flex', alignItems: 'center', gap: '8px' }}>
          <Zap size={20} color="var(--primary)" />
          Real-Time Shadow A/B Accuracy Comparison
        </h2>

        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))', gap: '16px' }}>
          {/* Active Model Details */}
          <div style={{ padding: '16px', borderRadius: 'var(--radius-md)', backgroundColor: 'var(--bg-secondary)', border: '1px solid var(--border-color)' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
              <span style={{ fontWeight: 600, color: 'var(--text-primary)' }}>Active Baseline ({evaluation.activeModelVersion})</span>
              <span style={{ padding: '2px 8px', borderRadius: '10px', fontSize: '0.75rem', backgroundColor: 'rgba(34, 197, 94, 0.15)', color: '#22c55e' }}>Active</span>
            </div>
            <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)', display: 'flex', flexDirection: 'column', gap: '6px' }}>
              <div>Mean Absolute Error (MAE): <strong>{evaluation.activeMae} RPS</strong></div>
              <div>Mean Absolute Percentage Error (MAPE): <strong>{evaluation.activeMape}%</strong></div>
              <div>Sample Size: <strong>{evaluation.activeSampleCount} requests</strong></div>
            </div>
          </div>

          {/* Shadow Model Details */}
          <div style={{ padding: '16px', borderRadius: 'var(--radius-md)', backgroundColor: 'var(--bg-secondary)', border: '1px solid var(--border-color)' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
              <span style={{ fontWeight: 600, color: 'var(--text-primary)' }}>Shadow Candidate ({evaluation.shadowModelVersion})</span>
              <span style={{ padding: '2px 8px', borderRadius: '10px', fontSize: '0.75rem', backgroundColor: 'rgba(59, 130, 246, 0.15)', color: '#3b82f6' }}>Shadow</span>
            </div>
            <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)', display: 'flex', flexDirection: 'column', gap: '6px' }}>
              <div>Mean Absolute Error (MAE): <strong>{evaluation.shadowMae} RPS</strong></div>
              <div>Mean Absolute Percentage Error (MAPE): <strong>{evaluation.shadowMape}%</strong></div>
              <div>Sample Size: <strong>{evaluation.shadowSampleCount} mirrored requests</strong></div>
              <div style={{ marginTop: '4px' }}>
                Auto-Promotion Status:{' '}
                {evaluation.shadowEligibleForPromotion ? (
                  <span style={{ color: '#22c55e', fontWeight: 600 }}>Eligible (&ge;10% lower MAE with &ge;20 samples)</span>
                ) : (
                  <span style={{ color: 'var(--text-muted)' }}>Collecting required validation samples...</span>
                )}
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Model Registry Table */}
      <div className="card" style={{ padding: '24px' }}>
        <h2 style={{ fontSize: '1.15rem', fontWeight: 600, margin: '0 0 16px', color: 'var(--text-primary)', display: 'flex', alignItems: 'center', gap: '8px' }}>
          <Layers size={20} color="var(--primary)" />
          Model Registry & Version Lifecycle
        </h2>

        <div style={{ overflowX: 'auto' }}>
          <table className="table" style={{ width: '100%', borderCollapse: 'collapse' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid var(--border-color)', textAlign: 'left', color: 'var(--text-muted)', fontSize: '0.85rem' }}>
                <th style={{ padding: '12px 16px' }}>Model ID</th>
                <th style={{ padding: '12px 16px' }}>Algorithm</th>
                <th style={{ padding: '12px 16px' }}>Version</th>
                <th style={{ padding: '12px 16px' }}>Status</th>
                <th style={{ padding: '12px 16px' }}>Training Window</th>
                <th style={{ padding: '12px 16px' }}>Validation MAE</th>
                <th style={{ padding: '12px 16px' }}>Trained At</th>
              </tr>
            </thead>
            <tbody>
              {(registry.models || []).map((m) => (
                <tr key={m.modelId} style={{ borderBottom: '1px solid var(--border-color)', fontSize: '0.9rem' }}>
                  <td style={{ padding: '12px 16px', fontWeight: 600, color: 'var(--text-primary)' }}>{m.modelId}</td>
                  <td style={{ padding: '12px 16px', color: 'var(--text-secondary)' }}>{m.algorithm}</td>
                  <td style={{ padding: '12px 16px', color: 'var(--text-secondary)' }}>v{m.version}</td>
                  <td style={{ padding: '12px 16px' }}>
                    <span
                      style={{
                        padding: '3px 8px',
                        borderRadius: '12px',
                        fontSize: '0.75rem',
                        fontWeight: 600,
                        backgroundColor:
                          m.status === 'ACTIVE'
                            ? 'rgba(34, 197, 94, 0.15)'
                            : m.status === 'SHADOW'
                            ? 'rgba(59, 130, 246, 0.15)'
                            : 'rgba(156, 163, 175, 0.15)',
                        color:
                          m.status === 'ACTIVE'
                            ? '#22c55e'
                            : m.status === 'SHADOW'
                            ? '#3b82f6'
                            : '#9ca3af',
                      }}
                    >
                      {m.status}
                    </span>
                  </td>
                  <td style={{ padding: '12px 16px', color: 'var(--text-muted)' }}>{m.trainingWindow}</td>
                  <td style={{ padding: '12px 16px', color: 'var(--text-primary)', fontWeight: 600 }}>
                    {m.metrics?.mae || 'N/A'}
                  </td>
                  <td style={{ padding: '12px 16px', color: 'var(--text-muted)', fontSize: '0.8rem' }}>
                    {m.trainedAt ? new Date(m.trainedAt).toLocaleDateString() : 'N/A'}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {/* MLOps Control Plane (ADMIN Only) */}
      <div className="card" style={{ padding: '24px' }}>
        <h2 style={{ fontSize: '1.15rem', fontWeight: 600, margin: '0 0 8px', color: 'var(--text-primary)', display: 'flex', alignItems: 'center', gap: '8px' }}>
          <Cpu size={20} color="var(--primary)" />
          MLOps Administrative Controls
        </h2>
        <p style={{ margin: '0 0 16px', color: 'var(--text-muted)', fontSize: '0.85rem' }}>
          Administrative actions for online incremental retraining, candidate promotion, and zero-downtime rollback.
        </p>

        <div style={{ display: 'flex', gap: '12px', flexWrap: 'wrap' }}>
          <button
            onClick={handleRetrain}
            disabled={!isAdmin}
            className="btn btn-primary"
            style={{ display: 'flex', alignItems: 'center', gap: '8px', padding: '10px 18px' }}
          >
            <Play size={16} />
            Trigger Incremental Retraining
          </button>

          <button
            onClick={handlePromote}
            disabled={!isAdmin || !registry.shadowModelId}
            className="btn btn-secondary"
            style={{ display: 'flex', alignItems: 'center', gap: '8px', padding: '10px 18px', borderColor: 'var(--primary)' }}
          >
            <GitPullRequest size={16} color="var(--primary)" />
            Promote Shadow Model
          </button>

          <button
            onClick={handleRollback}
            disabled={!isAdmin}
            className="btn btn-secondary"
            style={{ display: 'flex', alignItems: 'center', gap: '8px', padding: '10px 18px' }}
          >
            <RotateCcw size={16} />
            Rollback to Previous Version
          </button>

          <button
            onClick={handleSimulateTelemetry}
            className="btn btn-secondary"
            style={{ display: 'flex', alignItems: 'center', gap: '8px', padding: '10px 18px' }}
          >
            <Activity size={16} />
            Simulate Telemetry Batch
          </button>
        </div>
      </div>
    </div>
  );
};

export default MlOpsDashboard;
