import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import alertsApi from '../api/alertsApi';
import {
  Bell,
  AlertTriangle,
  CheckCircle2,
  XCircle,
  RefreshCw,
  Check,
  ShieldAlert,
} from 'lucide-react';
import Alert from '../components/Alert';
import Modal from '../components/Modal';

const Alerts = () => {
  const { activeTenant, user } = useAuth();
  const [alerts, setAlerts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Filters
  const [statusFilter, setStatusFilter] = useState('');
  const [severityFilter, setSeverityFilter] = useState('');

  // Resolve Modal
  const [resolvingAlert, setResolvingAlert] = useState(null);
  const [resolutionNotes, setResolutionNotes] = useState('');

  const loadAlerts = async () => {
    if (!activeTenant) return;
    setLoading(true);
    setError('');
    try {
      const res = await alertsApi.listAlerts(activeTenant.id, {
        status: statusFilter || undefined,
        severity: severityFilter || undefined,
        page: 0,
        size: 50,
      });
      setAlerts(res.data.content || []);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load operational alerts.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadAlerts();
  }, [activeTenant?.id, statusFilter, severityFilter]);

  const handleAcknowledge = async (alertId) => {
    try {
      const username = user?.email || 'sre@smartlb.ai';
      await alertsApi.acknowledgeAlert(activeTenant.id, alertId, username);
      setSuccess('Alert acknowledged.');
      loadAlerts();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to acknowledge alert.');
    }
  };

  const handleResolve = async (e) => {
    e.preventDefault();
    if (!resolvingAlert) return;
    try {
      const username = user?.email || 'sre@smartlb.ai';
      await alertsApi.resolveAlert(activeTenant.id, resolvingAlert.id, resolutionNotes, username);
      setSuccess('Alert resolved.');
      setResolvingAlert(null);
      setResolutionNotes('');
      loadAlerts();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to resolve alert.');
    }
  };

  const getSeverityBadge = (sev) => {
    switch (sev) {
      case 'CRITICAL':
        return (
          <span style={{ padding: '3px 8px', borderRadius: '4px', fontSize: '0.75rem', fontWeight: 700, backgroundColor: 'var(--danger-bg)', color: 'var(--danger)' }}>
            CRITICAL
          </span>
        );
      case 'WARNING':
        return (
          <span style={{ padding: '3px 8px', borderRadius: '4px', fontSize: '0.75rem', fontWeight: 700, backgroundColor: 'var(--warning-bg)', color: 'var(--warning)' }}>
            WARNING
          </span>
        );
      default:
        return (
          <span style={{ padding: '3px 8px', borderRadius: '4px', fontSize: '0.75rem', fontWeight: 700, backgroundColor: 'var(--bg-secondary)', color: 'var(--info)' }}>
            INFO
          </span>
        );
    }
  };

  if (!activeTenant) {
    return (
      <div className="card" style={{ textAlign: 'center', padding: '36px' }}>
        <p style={{ color: 'var(--text-secondary)' }}>Select an active tenant to view alerts.</p>
      </div>
    );
  }

  return (
    <div className="animate-fade-in" style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
      {/* Header */}
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: '16px' }}>
        <div>
          <h1 style={{ fontSize: '1.6rem', fontWeight: 700, color: '#fff' }}>
            Operational Alerts & Deduplication Center
          </h1>
          <p style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Real-time automated alerting for SLA breaches, downtime incidents & backend degradation
          </p>
        </div>

        <div style={{ display: 'flex', gap: '10px' }}>
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            style={{ padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff', fontSize: '0.85rem' }}
          >
            <option value="">All Statuses</option>
            <option value="OPEN">Open</option>
            <option value="ACKNOWLEDGED">Acknowledged</option>
            <option value="RESOLVED">Resolved</option>
          </select>

          <select
            value={severityFilter}
            onChange={(e) => setSeverityFilter(e.target.value)}
            style={{ padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff', fontSize: '0.85rem' }}
          >
            <option value="">All Severities</option>
            <option value="CRITICAL">Critical</option>
            <option value="WARNING">Warning</option>
            <option value="INFO">Info</option>
          </select>

          <button onClick={loadAlerts} className="btn btn-secondary" title="Refresh">
            <RefreshCw size={16} className={loading ? 'animate-spin' : ''} />
          </button>
        </div>
      </div>

      <Alert type="error" message={error} onClose={() => setError('')} />
      <Alert type="success" message={success} onClose={() => setSuccess('')} />

      {/* Alerts List */}
      <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
        {alerts.map((a) => (
          <div
            key={a.id}
            className="card"
            style={{
              padding: '16px 20px',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: '16px',
              borderLeft: a.severity === 'CRITICAL' ? '4px solid var(--danger)' : a.severity === 'WARNING' ? '4px solid var(--warning)' : '4px solid var(--info)',
            }}
          >
            <div style={{ display: 'flex', flexDirection: 'column', gap: '4px', flex: 1 }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                {getSeverityBadge(a.severity)}
                <span style={{ fontWeight: 600, fontSize: '0.95rem', color: '#fff' }}>{a.title}</span>
                <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>
                  {new Date(a.createdAt).toLocaleString()}
                </span>
              </div>

              <p style={{ fontSize: '0.85rem', color: 'var(--text-secondary)' }}>{a.message}</p>

              <div style={{ display: 'flex', gap: '16px', fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '2px' }}>
                <span>Type: <strong>{a.alertType}</strong></span>
                <span>Deduplication Key: <code style={{ backgroundColor: 'var(--bg-secondary)', padding: '2px 4px', borderRadius: '3px' }}>{a.deduplicationKey}</code></span>
                {a.acknowledgedBy && <span>Acked by: {a.acknowledgedBy}</span>}
                {a.resolvedBy && <span>Resolved by: {a.resolvedBy}</span>}
              </div>
            </div>

            {/* Status & Actions */}
            <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
              <span
                style={{
                  padding: '4px 8px',
                  borderRadius: '4px',
                  fontSize: '0.75rem',
                  fontWeight: 600,
                  backgroundColor: a.status === 'RESOLVED' ? 'var(--success-bg)' : a.status === 'ACKNOWLEDGED' ? 'var(--warning-bg)' : 'var(--danger-bg)',
                  color: a.status === 'RESOLVED' ? 'var(--success)' : a.status === 'ACKNOWLEDGED' ? 'var(--warning)' : 'var(--danger)',
                }}
              >
                {a.status}
              </span>

              {a.status === 'OPEN' && (
                <button
                  onClick={() => handleAcknowledge(a.id)}
                  className="btn btn-secondary"
                  style={{ fontSize: '0.8rem', padding: '6px 12px' }}
                >
                  <Check size={14} />
                  <span>Acknowledge</span>
                </button>
              )}

              {a.status !== 'RESOLVED' && (
                <button
                  onClick={() => {
                    setResolvingAlert(a);
                    setResolutionNotes('');
                  }}
                  className="btn btn-primary"
                  style={{ fontSize: '0.8rem', padding: '6px 12px' }}
                >
                  <CheckCircle2 size={14} />
                  <span>Resolve</span>
                </button>
              )}
            </div>
          </div>
        ))}

        {alerts.length === 0 && !loading && (
          <div className="card" style={{ textAlign: 'center', padding: '40px' }}>
            <CheckCircle2 size={36} color="var(--success)" style={{ margin: '0 auto 12px' }} />
            <h3 style={{ fontSize: '1.1rem', fontWeight: 600 }}>All Systems Nominal</h3>
            <p style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', marginTop: '4px' }}>
              No operational alerts currently match your filter criteria.
            </p>
          </div>
        )}
      </div>

      {/* Resolve Modal */}
      {resolvingAlert && (
        <Modal
          isOpen={true}
          onClose={() => setResolvingAlert(null)}
          title={`Resolve Alert #${resolvingAlert.id}`}
        >
          <form onSubmit={handleResolve} style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
            <div>
              <div style={{ fontSize: '0.85rem', fontWeight: 600, color: '#fff', marginBottom: '6px' }}>
                {resolvingAlert.title}
              </div>
              <p style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>{resolvingAlert.message}</p>
            </div>

            <div>
              <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: '4px' }}>
                Resolution Notes / Root Cause *
              </label>
              <textarea
                required
                rows={4}
                placeholder="Describe root cause and mitigation (e.g. backend scaled up, transient network recovered)"
                value={resolutionNotes}
                onChange={(e) => setResolutionNotes(e.target.value)}
                style={{ width: '100%', padding: '8px 12px', backgroundColor: 'var(--bg-surface)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-sm)', color: '#fff' }}
              />
            </div>

            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
              <button type="button" onClick={() => setResolvingAlert(null)} className="btn btn-secondary">
                Cancel
              </button>
              <button type="submit" className="btn btn-primary">
                Confirm Resolution
              </button>
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
};

export default Alerts;

