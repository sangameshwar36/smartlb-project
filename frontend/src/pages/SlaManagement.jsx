import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import apiClient from '../api/client';
import slaApi from '../api/slaApi';
import {
  ShieldCheck,
  ShieldAlert,
  Plus,
  Play,
  Trash2,
  RefreshCw,
  Clock,
  CheckCircle2,
  AlertTriangle,
  XCircle,
  HelpCircle,
} from 'lucide-react';
import Alert from '../components/Alert';
import Modal from '../components/Modal';

const SlaManagement = () => {
  const { activeTenant } = useAuth();
  const [slas, setSlas] = useState([]);
  const [websites, setWebsites] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Selected SLA for compliance details modal
  const [selectedSla, setSelectedSla] = useState(null);
  const [compliance, setCompliance] = useState(null);
  const [complianceLoading, setComplianceLoading] = useState(false);

  // Create Modal
  const [isCreateOpen, setIsCreateOpen] = useState(false);
  const [formData, setFormData] = useState({
    name: '',
    description: '',
    websiteId: '',
    targetAvailabilityPct: 99.9,
    maxLatencyMs: 300,
    targetLatencyPct: 95.0,
    maxErrorRatePct: 1.0,
    measurementWindowHours: 24,
  });

  const loadData = async () => {
    if (!activeTenant) return;
    setLoading(true);
    setError('');
    try {
      const [slaRes, webRes] = await Promise.all([
        slaApi.listSlas(activeTenant.id),
        apiClient.get(`/tenants/${activeTenant.id}/websites?size=100`),
      ]);
      setSlas(slaRes.data || []);
      setWebsites(webRes.data.content || []);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load SLA configurations.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [activeTenant?.id]);

  const viewCompliance = async (sla) => {
    setSelectedSla(sla);
    setCompliance(null);
    setComplianceLoading(true);
    try {
      const res = await slaApi.getCompliance(activeTenant.id, sla.id);
      setCompliance(res.data);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load SLA compliance details.');
    } finally {
      setComplianceLoading(false);
    }
  };

  const handleEvaluateNow = async (slaId) => {
    try {
      await slaApi.evaluateSla(activeTenant.id, slaId);
      setSuccess('SLA evaluated successfully.');
      loadData();
      if (selectedSla && selectedSla.id === slaId) {
        viewCompliance(selectedSla);
      }
    } catch (err) {
      setError(err.response?.data?.message || 'Evaluation failed.');
    }
  };

  const handleDeleteSla = async (slaId) => {
    if (!window.confirm('Are you sure you want to delete this SLA definition?')) return;
    try {
      await slaApi.deleteSla(activeTenant.id, slaId);
      setSuccess('SLA deleted.');
      if (selectedSla?.id === slaId) setSelectedSla(null);
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to delete SLA.');
    }
  };

  const handleCreateSla = async (e) => {
    e.preventDefault();
    try {
      const payload = {
        name: formData.name,
        description: formData.description,
        websiteId: formData.websiteId ? Number(formData.websiteId) : null,
        targetAvailabilityPct: Number(formData.targetAvailabilityPct),
        maxLatencyMs: Number(formData.maxLatencyMs),
        targetLatencyPct: Number(formData.targetLatencyPct),
        maxErrorRatePct: Number(formData.maxErrorRatePct),
        measurementWindowHours: Number(formData.measurementWindowHours),
      };
      await slaApi.createSla(activeTenant.id, payload);
      setSuccess('SLA configuration created successfully.');
      setIsCreateOpen(false);
      setFormData({
        name: '',
        description: '',
        websiteId: '',
        targetAvailabilityPct: 99.9,
        maxLatencyMs: 300,
        targetLatencyPct: 95.0,
        maxErrorRatePct: 1.0,
        measurementWindowHours: 24,
      });
      loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to create SLA.');
    }
  };

  const getStatusBadge = (status) => {
    switch (status) {
      case 'COMPLIANT':
        return (
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '4px', padding: '4px 8px', borderRadius: '4px', fontSize: '0.75rem', fontWeight: 600, backgroundColor: 'var(--success-bg)', color: 'var(--success)' }}>
            <CheckCircle2 size={13} /> COMPLIANT
          </span>
        );
      case 'AT_RISK':
        return (
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '4px', padding: '4px 8px', borderRadius: '4px', fontSize: '0.75rem', fontWeight: 600, backgroundColor: 'var(--warning-bg)', color: 'var(--warning)' }}>
            <AlertTriangle size={13} /> AT RISK
          </span>
        );
      case 'BREACHED':
        return (
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '4px', padding: '4px 8px', borderRadius: '4px', fontSize: '0.75rem', fontWeight: 600, backgroundColor: 'var(--danger-bg)', color: 'var(--danger)' }}>
            <XCircle size={13} /> BREACHED
          </span>
        );
      default:
        return (
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '4px', padding: '4px 8px', borderRadius: '4px', fontSize: '0.75rem', fontWeight: 600, backgroundColor: 'var(--bg-secondary)', color: 'var(--text-muted)' }}>
            <HelpCircle size={13} /> {status || 'INSUFFICIENT DATA'}
          </span>
        );
    }
  };

  if (!activeTenant) {
    return (
      <div className="card" style={{ textAlign: 'center', padding: '36px' }}>
        <p style={{ color: 'var(--text-secondary)' }}>Select an active tenant to manage SLAs.</p>
      </div>
    );
  }

  return (
    <div className="animate-fade-in" style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
      {/* Header */}
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: '16px' }}>
        <div>
          <h1 style={{ fontSize: '1.6rem', fontWeight: 700, color: '#fff' }}>
            Service Level Agreement (SLA) Management
          </h1>
          <p style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Configure uptime, latency & error-rate objectives with automated error budget calculation
          </p>
        </div>

        <div style={{ display: 'flex', gap: '10px' }}>
          <button onClick={() => setIsCreateOpen(true)} className="btn btn-primary">
            <Plus size={16} />
            <span>Define New SLA</span>
          </button>
          <button onClick={loadData} className="btn btn-secondary" title="Refresh">
            <RefreshCw size={16} className={loading ? 'animate-spin' : ''} />
          </button>
        </div>
      </div>

      <Alert type="error" message={error} onClose={() => setError('')} />
      <Alert type="success" message={success} onClose={() => setSuccess('')} />

      {/* SLA Cards Grid */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(340px, 1fr))', gap: '16px' }}>
        {slas.map((sla) => (
          <div key={sla.id} className="card" style={{ padding: '20px', display: 'flex', flexDirection: 'column', gap: '14px' }}>
            <div style={{ display: 'flex', alignItems: 'flex-start', justifyContent: 'space-between' }}>
              <div>
                <h3 style={{ fontSize: '1.05rem', fontWeight: 600, color: '#fff' }}>{sla.name}</h3>
                <p style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: '2px' }}>
                  {sla.websiteId ? `Scoped to Website #${sla.websiteId}` : 'Tenant-wide scope'}
                </p>
              </div>
              {getStatusBadge(sla.currentStatus)}
            </div>

            <p style={{ fontSize: '0.82rem', color: 'var(--text-muted)' }}>
              {sla.description || 'No description provided.'}
            </p>

            {/* Target dimensions */}
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '8px', padding: '10px', backgroundColor: 'var(--bg-secondary)', borderRadius: 'var(--radius-sm)', fontSize: '0.8rem' }}>
              <div>
                <span style={{ color: 'var(--text-muted)' }}>Uptime Target:</span>{' '}
                <strong style={{ color: 'var(--success)' }}>{sla.targetAvailabilityPct}%</strong>
              </div>
              <div>
                <span style={{ color: 'var(--text-muted)' }}>Max Latency:</span>{' '}
                <strong>{sla.maxLatencyMs} ms</strong>
              </div>
              <div>
                <span style={{ color: 'var(--text-muted)' }}>Target Latency:</span>{' '}
                <strong>{sla.targetLatencyPct}%</strong>
              </div>
              <div>
                <span style={{ color: 'var(--text-muted)' }}>Max Error Rate:</span>{' '}
                <strong>{sla.maxErrorRatePct}%</strong>
              </div>
            </div>

            {/* Actions */}
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', borderTop: '1px solid var(--border-color)', paddingTop: '12px' }}>
              <button
                onClick={() => viewCompliance(sla)}
                className="btn btn-secondary"
                style={{ fontSize: '0.8rem', padding: '6px 12px' }}
              >
                View Compliance
              </button>

              <div style={{ display: 'flex', gap: '6px' }}>
                <button
                  onClick={() => handleEvaluateNow(sla.id)}
                  className="btn btn-secondary"
                  title="Run Evaluation Now"
                  style={{ padding: '6px 10px' }}
                >
                  <Play size={14} />
                </button>
                <button
                  onClick={() => handleDeleteSla(sla.id)}
                  className="btn btn-secondary"
                  title="Delete SLA"
                  style={{ padding: '6px 10px', color: 'var(--danger)' }}
                >
                  <Trash2 size={14} />
                </button>
              </div>
            </div>
          </div>
        ))}

        {slas.length === 0 && !loading && (
          <div className="card" style={{ gridColumn: '1 / -1', textAlign: 'center', padding: '40px' }}>
            <ShieldCheck size={36} color="var(--primary)" style={{ margin: '0 auto 12px' }} />
            <h3 style={{ fontSize: '1.1rem', fontWeight: 600 }}>No SLAs Configured</h3>
            <p style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', marginTop: '4px', maxWidth: '400px', margin: '0 auto' }}>
              Define uptime and performance targets for your load-balanced websites to enable automated compliance reporting and alerting.
            </p>
          </div>
        )}
      </div>

      {/* Compliance Details Modal */}
      {selectedSla && (
        <Modal
          isOpen={true}
          onClose={() => setSelectedSla(null)}
          title={`SLA Compliance: ${selectedSla.name}`}
          maxWidth="680px"
        >
          {complianceLoading ? (
            <div style={{ textAlign: 'center', padding: '30px' }}>Loading evaluation details...</div>
          ) : compliance ? (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '18px' }}>
              {/* Compliance status banner */}
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', padding: '14px', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-secondary)', border: '1px solid var(--border-color)' }}>
                <div>
                  <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>Current Status</div>
                  <div style={{ marginTop: '4px' }}>{getStatusBadge(compliance.status)}</div>
                </div>
                <div>
                  <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>Measurement Window</div>
                  <div style={{ fontWeight: 600, fontSize: '0.9rem', marginTop: '2px' }}>
                    {selectedSla.measurementWindowHours} Hours
                  </div>
                </div>
                <div>
                  <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>Evaluated At</div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: '2px' }}>
                    {compliance.evaluatedAt ? new Date(compliance.evaluatedAt).toLocaleTimeString() : 'Just now'}
                  </div>
                </div>
              </div>

              {/* Metric Comparison */}
              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' }}>
                <div style={{ padding: '14px', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-secondary)' }}>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Availability (Actual / Target)</div>
                  <div style={{ fontSize: '1.3rem', fontWeight: 700, color: 'var(--success)', marginTop: '4px' }}>
                    {compliance.actualAvailabilityPct?.toFixed(3)}%
                    <span style={{ fontSize: '0.85rem', color: 'var(--text-muted)', fontWeight: 400 }}> / {compliance.targetAvailabilityPct}%</span>
                  </div>
                </div>

                <div style={{ padding: '14px', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-secondary)' }}>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Remaining Error Budget</div>
                  <div style={{ fontSize: '1.3rem', fontWeight: 700, color: (compliance.remainingErrorBudgetPct || 0) < 20 ? 'var(--danger)' : 'var(--info)', marginTop: '4px' }}>
                    {compliance.remainingErrorBudgetPct != null ? `${compliance.remainingErrorBudgetPct.toFixed(1)}%` : 'N/A'}
                  </div>
                </div>

                <div style={{ padding: '14px', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-secondary)' }}>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>P95 Latency</div>
                  <div style={{ fontSize: '1.3rem', fontWeight: 700, color: '#fff', marginTop: '4px' }}>
                    {compliance.actualP95LatencyMs != null ? `${compliance.actualP95LatencyMs.toFixed(1)} ms` : 'N/A'}
                  </div>
                </div>

                <div style={{ padding: '14px', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-secondary)' }}>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>5xx Error Rate</div>
                  <div style={{ fontSize: '1.3rem', fontWeight: 700, color: '#fff', marginTop: '4px' }}>
                    {compliance.actualErrorRatePct != null ? `${compliance.actualErrorRatePct.toFixed(2)}%` : '0.00%'}
                  </div>
                </div>
              </div>

              {/* Violations List */}
              <div>
                <h4 style={{ fontSize: '0.95rem', fontWeight: 600, marginBottom: '8px' }}>Recent Violations Evidence</h4>
                {(!compliance.recentViolations || compliance.recentViolations.length === 0) ? (
                  <div style={{ padding: '12px', textAlign: 'center', backgroundColor: 'var(--bg-secondary)', borderRadius: 'var(--radius-sm)', fontSize: '0.82rem', color: 'var(--text-muted)' }}>
                    No recorded SLA violations in this measurement window.
                  </div>
                ) : (
                  <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.8rem' }}>
                    <thead>
                      <tr style={{ textAlign: 'left', borderBottom: '1px solid var(--border-color)', color: 'var(--text-muted)' }}>
                        <th style={{ padding: '6px' }}>Timestamp</th>
                        <th style={{ padding: '6px' }}>Dimension</th>
                        <th style={{ padding: '6px' }}>Target</th>
                        <th style={{ padding: '6px' }}>Observed</th>
                        <th style={{ padding: '6px' }}>Severity</th>
                      </tr>
                    </thead>
                    <tbody>
                      {compliance.recentViolations.map((v) => (
                        <tr key={v.id} style={{ borderBottom: '1px solid rgba(255,255,255,0.04)' }}>
                          <td style={{ padding: '6px', color: 'var(--text-secondary)' }}>{new Date(v.timestamp).toLocaleTimeString()}</td>
                          <td style={{ padding: '6px', fontWeight: 600 }}>{v.violationType}</td>
                          <td style={{ padding: '6px' }}>{v.targetValue}</td>
                          <td style={{ padding: '6px', color: 'var(--danger)' }}>{v.actualValue}</td>
                          <td style={{ padding: '6px' }}>{v.severity}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                )}
              </div>
            </div>
          ) : (
            <div style={{ textAlign: 'center', padding: '24px', color: 'var(--text-muted)' }}>
              No compliance data available. Click "Evaluate Now" to perform an initial calculation.
            </div>
          )}
        </Modal>
      )}

      {/* Create SLA Modal */}
      <Modal isOpen={isCreateOpen} onClose={() => setIsCreateOpen(false)} title="Define Service Level Agreement">
        <form onSubmit={handleCreateSla} style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
          <div>
            <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
              SLA Name *
            </label>
            <input
              type="text"
              required
              placeholder="e.g. Production High-Availability SLA"
              value={formData.name}
              onChange={(e) => setFormData({ ...formData, name: e.target.value })}
              style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
            />
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
              Scope to Website (Optional)
            </label>
            <select
              value={formData.websiteId}
              onChange={(e) => setFormData({ ...formData, websiteId: e.target.value })}
              style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
            >
              <option value="">Tenant-Wide Scope (All Websites)</option>
              {websites.map((w) => (
                <option key={w.id} value={w.id}>
                  {w.name} ({w.domain})
                </option>
              ))}
            </select>
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' }}>
            <div>
              <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                Availability Target (%) *
              </label>
              <input
                type="number"
                step="0.01"
                min="90"
                max="99.999"
                required
                value={formData.targetAvailabilityPct}
                onChange={(e) => setFormData({ ...formData, targetAvailabilityPct: e.target.value })}
                style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                Max Latency (ms) *
              </label>
              <input
                type="number"
                min="10"
                required
                value={formData.maxLatencyMs}
                onChange={(e) => setFormData({ ...formData, maxLatencyMs: e.target.value })}
                style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
              />
            </div>
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' }}>
            <div>
              <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                Target Latency Percentile (%) *
              </label>
              <input
                type="number"
                step="1"
                min="50"
                max="99"
                required
                value={formData.targetLatencyPct}
                onChange={(e) => setFormData({ ...formData, targetLatencyPct: e.target.value })}
                style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                Max 5xx Error Rate (%) *
              </label>
              <input
                type="number"
                step="0.1"
                min="0"
                max="50"
                required
                value={formData.maxErrorRatePct}
                onChange={(e) => setFormData({ ...formData, maxErrorRatePct: e.target.value })}
                style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
              />
            </div>
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
              Measurement Window (Hours) *
            </label>
            <input
              type="number"
              min="1"
              max="720"
              required
              value={formData.measurementWindowHours}
              onChange={(e) => setFormData({ ...formData, measurementWindowHours: e.target.value })}
              style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
            />
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '10px' }}>
            <button type="button" onClick={() => setIsCreateOpen(false)} className="btn btn-secondary">
              Cancel
            </button>
            <button type="submit" className="btn btn-primary">
              Create SLA
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
};

export default SlaManagement;

