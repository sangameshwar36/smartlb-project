import React, { useState, useEffect, useCallback } from 'react';
import { useAuth } from '../context/AuthContext';
import apiClient from '../api/client';
import {
  ShieldAlert,
  ShieldCheck,
  AlertTriangle,
  AlertCircle,
  CheckCircle,
  RefreshCw,
  Zap,
  Server,
  Activity,
  Play,
  RotateCcw,
  Check,
  Clock,
  Cpu,
  Layers,
  ArrowUpRight,
  TrendingUp,
} from 'lucide-react';
import Alert from '../components/Alert';
import Modal from '../components/Modal';

const Anomalies = () => {
  const { activeTenant } = useAuth();
  const [websites, setWebsites] = useState([]);
  const [selectedWebsiteId, setSelectedWebsiteId] = useState('');
  
  const [overview, setOverview] = useState(null);
  const [circuitBreakers, setCircuitBreakers] = useState([]);
  const [incidents, setIncidents] = useState([]);
  const [anomalies, setAnomalies] = useState([]);
  const [recoveryHistory, setRecoveryHistory] = useState([]);

  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [evaluating, setEvaluating] = useState(false);
  const [error, setError] = useState('');
  const [actionSuccess, setActionSuccess] = useState('');

  // Filtering
  const [severityFilter, setSeverityFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');

  // Modal for resolving incident
  const [resolvingIncident, setResolvingIncident] = useState(null);
  const [resolutionNotes, setResolutionNotes] = useState('');
  const [submittingResolution, setSubmittingResolution] = useState(false);

  // Fetch Websites
  useEffect(() => {
    const fetchWebsites = async () => {
      if (!activeTenant) return;
      try {
        const res = await apiClient.get(`/tenants/${activeTenant.id}/websites?size=100`);
        const list = res.data?.content || [];
        setWebsites(list);
        if (list.length > 0 && !selectedWebsiteId) {
          setSelectedWebsiteId(list[0].id.toString());
        }
      } catch (err) {
        setError(err.response?.data?.message || 'Failed to load websites for tenant.');
      }
    };
    fetchWebsites();
  }, [activeTenant]);

  // Fetch all Anomaly & Self-Healing Data
  const fetchData = useCallback(async (isManualRefresh = false) => {
    if (!activeTenant || !selectedWebsiteId) return;
    if (isManualRefresh) setRefreshing(true);
    else setLoading(true);
    setError('');

    try {
      const baseUrl = `/tenants/${activeTenant.id}/websites/${selectedWebsiteId}`;
      const [overviewRes, cbRes, incidentsRes, anomaliesRes, recoveryRes] = await Promise.all([
        apiClient.get(`${baseUrl}/anomalies/overview`),
        apiClient.get(`${baseUrl}/circuit-breakers`),
        apiClient.get(`${baseUrl}/incidents?size=25`),
        apiClient.get(`${baseUrl}/anomalies?size=25`),
        apiClient.get(`${baseUrl}/recovery/history?size=25`),
      ]);

      setOverview(overviewRes.data);
      setCircuitBreakers(cbRes.data || []);
      setIncidents(incidentsRes.data?.content || []);
      setAnomalies(anomaliesRes.data?.content || []);
      setRecoveryHistory(recoveryRes.data?.content || []);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to fetch anomaly detection and healing data.');
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, [activeTenant, selectedWebsiteId]);

  useEffect(() => {
    fetchData();
    const interval = setInterval(() => {
      fetchData(true);
    }, 15000);
    return () => clearInterval(interval);
  }, [fetchData]);

  // Trigger On-Demand Evaluation
  const handleTriggerEvaluation = async () => {
    if (!activeTenant || !selectedWebsiteId) return;
    setEvaluating(true);
    setError('');
    setActionSuccess('');
    try {
      const res = await apiClient.post(`/tenants/${activeTenant.id}/websites/${selectedWebsiteId}/anomalies/evaluate`);
      const count = res.data?.length || 0;
      setActionSuccess(`Evaluation completed: ${count} anomalous condition(s) evaluated.`);
      await fetchData(true);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to trigger anomaly evaluation.');
    } finally {
      setEvaluating(false);
    }
  };

  // Reset Circuit Breaker
  const handleResetCircuitBreaker = async (backendId) => {
    if (!activeTenant || !selectedWebsiteId) return;
    try {
      await apiClient.post(`/tenants/${activeTenant.id}/websites/${selectedWebsiteId}/circuit-breakers/${backendId}/reset`);
      setActionSuccess(`Circuit breaker for backend #${backendId} reset to CLOSED.`);
      await fetchData(true);
    } catch (err) {
      setError(err.response?.data?.message || `Failed to reset circuit breaker for backend #${backendId}.`);
    }
  };

  // Acknowledge Incident
  const handleAcknowledge = async (incidentId) => {
    if (!activeTenant || !selectedWebsiteId) return;
    try {
      await apiClient.post(`/tenants/${activeTenant.id}/websites/${selectedWebsiteId}/incidents/${incidentId}/acknowledge`);
      setActionSuccess(`Incident #${incidentId} acknowledged.`);
      await fetchData(true);
    } catch (err) {
      setError(err.response?.data?.message || `Failed to acknowledge incident #${incidentId}.`);
    }
  };

  // Resolve Incident
  const handleResolveSubmit = async (e) => {
    e.preventDefault();
    if (!activeTenant || !selectedWebsiteId || !resolvingIncident) return;
    setSubmittingResolution(true);
    try {
      await apiClient.post(
        `/tenants/${activeTenant.id}/websites/${selectedWebsiteId}/incidents/${resolvingIncident.id}/resolve`,
        { notes: resolutionNotes || 'Resolved manually via operations console' }
      );
      setActionSuccess(`Incident #${resolvingIncident.id} marked as RESOLVED.`);
      setResolvingIncident(null);
      setResolutionNotes('');
      await fetchData(true);
    } catch (err) {
      setError(err.response?.data?.message || `Failed to resolve incident #${resolvingIncident.id}.`);
    } finally {
      setSubmittingResolution(false);
    }
  };

  // Filtered Incidents
  const filteredIncidents = incidents.filter((inc) => {
    if (severityFilter !== 'ALL' && inc.severity !== severityFilter) return false;
    if (statusFilter !== 'ALL' && inc.status !== statusFilter) return false;
    return true;
  });

  const getSeverityBadge = (severity) => {
    switch (severity) {
      case 'CRITICAL':
        return { bg: 'rgba(239, 68, 68, 0.2)', color: '#ef4444', border: 'rgba(239, 68, 68, 0.4)' };
      case 'HIGH':
        return { bg: 'rgba(249, 115, 22, 0.2)', color: '#f97316', border: 'rgba(249, 115, 22, 0.4)' };
      case 'MEDIUM':
        return { bg: 'rgba(245, 158, 11, 0.2)', color: '#f59e0b', border: 'rgba(245, 158, 11, 0.4)' };
      case 'LOW':
      default:
        return { bg: 'rgba(59, 130, 246, 0.2)', color: '#3b82f6', border: 'rgba(59, 130, 246, 0.4)' };
    }
  };

  const getStatusBadge = (status) => {
    switch (status) {
      case 'OPEN':
        return { bg: 'rgba(239, 68, 68, 0.15)', color: '#ef4444' };
      case 'MITIGATING':
        return { bg: 'rgba(245, 158, 11, 0.15)', color: '#f59e0b' };
      case 'ACKNOWLEDGED':
        return { bg: 'rgba(59, 130, 246, 0.15)', color: '#3b82f6' };
      case 'RESOLVED':
        return { bg: 'rgba(16, 185, 129, 0.15)', color: '#10b981' };
      default:
        return { bg: 'rgba(148, 163, 184, 0.15)', color: '#94a3b8' };
    }
  };

  const getCbStateBadge = (state) => {
    switch (state) {
      case 'CLOSED':
        return { bg: 'rgba(16, 185, 129, 0.15)', color: '#10b981', label: 'CLOSED (HEALTHY)' };
      case 'OPEN':
        return { bg: 'rgba(239, 68, 68, 0.2)', color: '#ef4444', label: 'OPEN (ISOLATED)' };
      case 'HALF_OPEN':
        return { bg: 'rgba(245, 158, 11, 0.2)', color: '#f59e0b', label: 'HALF_OPEN (PROBING)' };
      default:
        return { bg: 'rgba(148, 163, 184, 0.15)', color: '#94a3b8', label: state };
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
      {/* Top Header & Controls */}
      <div
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          flexWrap: 'wrap',
          gap: '16px',
        }}
      >
        <div>
          <h1 style={{ fontSize: '24px', fontWeight: 700, color: 'var(--text-primary)', display: 'flex', alignItems: 'center', gap: '10px' }}>
            <ShieldAlert size={28} color="#ef4444" />
            AI Anomaly Detection & Self-Healing
          </h1>
          <p style={{ color: 'var(--text-secondary)', fontSize: '14px', marginTop: '4px' }}>
            Multi-layer telemetry scoring, Isolation Forest intelligence, circuit breaking, and autonomous recovery.
          </p>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '12px', flexWrap: 'wrap' }}>
          {/* Website Selector */}
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <label style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>Website:</label>
            <select
              value={selectedWebsiteId}
              onChange={(e) => setSelectedWebsiteId(e.target.value)}
              style={{
                backgroundColor: 'var(--bg-secondary)',
                border: '1px solid var(--border-color)',
                color: 'var(--text-primary)',
                padding: '8px 12px',
                borderRadius: 'var(--radius-sm)',
                outline: 'none',
              }}
            >
              {websites.map((w) => (
                <option key={w.id} value={w.id}>
                  {w.name} ({w.domain})
                </option>
              ))}
            </select>
          </div>

          {/* Trigger Evaluation */}
          <button
            onClick={handleTriggerEvaluation}
            disabled={evaluating || !selectedWebsiteId}
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
              backgroundColor: 'var(--primary)',
              color: '#fff',
              border: 'none',
              padding: '8px 14px',
              borderRadius: 'var(--radius-sm)',
              cursor: evaluating ? 'not-allowed' : 'pointer',
              fontWeight: 500,
              fontSize: '13px',
              transition: 'var(--transition)',
              opacity: evaluating ? 0.7 : 1,
            }}
          >
            <Play size={14} className={evaluating ? 'animate-spin' : ''} />
            {evaluating ? 'Evaluating...' : 'Run Anomaly Scan'}
          </button>

          {/* Refresh Button */}
          <button
            onClick={() => fetchData(true)}
            disabled={refreshing}
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
              backgroundColor: 'var(--bg-secondary)',
              color: 'var(--text-primary)',
              border: '1px solid var(--border-color)',
              padding: '8px 14px',
              borderRadius: 'var(--radius-sm)',
              cursor: 'pointer',
              fontSize: '13px',
              transition: 'var(--transition)',
            }}
          >
            <RefreshCw size={14} className={refreshing ? 'animate-spin' : ''} />
            Refresh
          </button>
        </div>
      </div>

      {/* Notifications */}
      {error && <Alert type="danger" message={error} onClose={() => setError('')} />}
      {actionSuccess && <Alert type="success" message={actionSuccess} onClose={() => setActionSuccess('')} />}

      {/* Overview Metric Cards */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
          gap: '16px',
        }}
      >
        <div style={{ backgroundColor: 'var(--bg-secondary)', padding: '20px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', color: 'var(--text-secondary)' }}>
            <span style={{ fontSize: '13px', fontWeight: 500 }}>Active Incidents</span>
            <AlertCircle size={18} color="#ef4444" />
          </div>
          <div style={{ fontSize: '28px', fontWeight: 700, color: 'var(--text-primary)', marginTop: '8px' }}>
            {overview ? overview.openIncidents : '--'}
          </div>
          <div style={{ fontSize: '12px', color: 'var(--text-muted)', marginTop: '4px' }}>
            Open or mitigating incidents
          </div>
        </div>

        <div style={{ backgroundColor: 'var(--bg-secondary)', padding: '20px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', color: 'var(--text-secondary)' }}>
            <span style={{ fontSize: '13px', fontWeight: 500 }}>Critical / High Anomalies</span>
            <ShieldAlert size={18} color="#f97316" />
          </div>
          <div style={{ fontSize: '28px', fontWeight: 700, color: 'var(--text-primary)', marginTop: '8px' }}>
            {overview ? `${overview.criticalCount} / ${overview.highCount}` : '-- / --'}
          </div>
          <div style={{ fontSize: '12px', color: 'var(--text-muted)', marginTop: '4px' }}>
            Requiring immediate attention
          </div>
        </div>

        <div style={{ backgroundColor: 'var(--bg-secondary)', padding: '20px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', color: 'var(--text-secondary)' }}>
            <span style={{ fontSize: '13px', fontWeight: 500 }}>Total Anomalies Recorded</span>
            <TrendingUp size={18} color="#3b82f6" />
          </div>
          <div style={{ fontSize: '28px', fontWeight: 700, color: 'var(--text-primary)', marginTop: '8px' }}>
            {overview ? overview.totalAnomalies : '--'}
          </div>
          <div style={{ fontSize: '12px', color: 'var(--text-muted)', marginTop: '4px' }}>
            Historical baseline deviations
          </div>
        </div>

        <div style={{ backgroundColor: 'var(--bg-secondary)', padding: '20px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', color: 'var(--text-secondary)' }}>
            <span style={{ fontSize: '13px', fontWeight: 500 }}>AI Intelligence Model</span>
            <Cpu size={18} color="#10b981" />
          </div>
          <div style={{ fontSize: '18px', fontWeight: 700, color: 'var(--text-primary)', marginTop: '12px', display: 'flex', alignItems: 'center', gap: '8px' }}>
            <span>{overview?.activeModelVersion || 'Isolation Forest'}</span>
            <span
              style={{
                fontSize: '11px',
                padding: '2px 8px',
                borderRadius: '12px',
                backgroundColor: overview?.mlServiceHealthy ? 'rgba(16, 185, 129, 0.2)' : 'rgba(239, 68, 68, 0.2)',
                color: overview?.mlServiceHealthy ? '#10b981' : '#ef4444',
              }}
            >
              {overview?.mlServiceHealthy ? 'ONLINE' : 'STANDBY'}
            </span>
          </div>
          <div style={{ fontSize: '12px', color: 'var(--text-muted)', marginTop: '4px' }}>
            Unsupervised holdout scoring
          </div>
        </div>
      </div>

      {/* Circuit Breakers Operational Status */}
      <div style={{ backgroundColor: 'var(--bg-secondary)', padding: '20px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
          <div>
            <h2 style={{ fontSize: '16px', fontWeight: 600, color: 'var(--text-primary)', display: 'flex', alignItems: 'center', gap: '8px' }}>
              <Zap size={18} color="#f59e0b" />
              Backend Circuit Breaker Status
            </h2>
            <p style={{ fontSize: '12px', color: 'var(--text-secondary)', marginTop: '2px' }}>
              Real-time failover circuit states. Tripped backends are isolated from the proxy pool to prevent cascading failure.
            </p>
          </div>
        </div>

        {circuitBreakers.length === 0 ? (
          <div style={{ padding: '24px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '13px' }}>
            No backend servers configured for this website.
          </div>
        ) : (
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: '14px' }}>
            {circuitBreakers.map((cb) => {
              const badge = getCbStateBadge(cb.state);
              return (
                <div
                  key={cb.backendId}
                  style={{
                    backgroundColor: 'var(--bg-surface)',
                    border: '1px solid var(--border-color)',
                    borderRadius: 'var(--radius-sm)',
                    padding: '16px',
                    display: 'flex',
                    flexDirection: 'column',
                    gap: '10px',
                  }}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start' }}>
                    <div>
                      <div style={{ fontWeight: 600, color: 'var(--text-primary)', fontSize: '14px' }}>{cb.name}</div>
                      <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                        {cb.host}:{cb.port}
                      </div>
                    </div>
                    <span
                      style={{
                        fontSize: '11px',
                        fontWeight: 600,
                        padding: '3px 8px',
                        borderRadius: '12px',
                        backgroundColor: badge.bg,
                        color: badge.color,
                      }}
                    >
                      {badge.label}
                    </span>
                  </div>

                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontSize: '12px', color: 'var(--text-secondary)', marginTop: '4px' }}>
                    <span>In-Flight Requests: <strong>{cb.activeRequests}</strong></span>
                    {cb.state !== 'CLOSED' && (
                      <button
                        onClick={() => handleResetCircuitBreaker(cb.backendId)}
                        style={{
                          display: 'flex',
                          alignItems: 'center',
                          gap: '4px',
                          backgroundColor: 'rgba(99, 102, 241, 0.15)',
                          color: '#818cf8',
                          border: '1px solid rgba(99, 102, 241, 0.3)',
                          padding: '4px 8px',
                          borderRadius: '4px',
                          cursor: 'pointer',
                          fontSize: '11px',
                          fontWeight: 500,
                        }}
                      >
                        <RotateCcw size={12} />
                        Reset Circuit
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Incidents Management Section */}
      <div style={{ backgroundColor: 'var(--bg-secondary)', padding: '20px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px', marginBottom: '16px' }}>
          <div>
            <h2 style={{ fontSize: '16px', fontWeight: 600, color: 'var(--text-primary)', display: 'flex', alignItems: 'center', gap: '8px' }}>
              <AlertTriangle size={18} color="#ef4444" />
              Incidents & Escalations
            </h2>
            <p style={{ fontSize: '12px', color: 'var(--text-secondary)', marginTop: '2px' }}>
              Deduplicated operational incidents generated by detected anomalies.
            </p>
          </div>

          {/* Filters */}
          <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
            <select
              value={severityFilter}
              onChange={(e) => setSeverityFilter(e.target.value)}
              style={{
                backgroundColor: 'var(--bg-surface)',
                border: '1px solid var(--border-color)',
                color: 'var(--text-primary)',
                padding: '6px 10px',
                borderRadius: 'var(--radius-sm)',
                fontSize: '12px',
              }}
            >
              <option value="ALL">All Severities</option>
              <option value="CRITICAL">Critical</option>
              <option value="HIGH">High</option>
              <option value="MEDIUM">Medium</option>
              <option value="LOW">Low</option>
            </select>

            <select
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              style={{
                backgroundColor: 'var(--bg-surface)',
                border: '1px solid var(--border-color)',
                color: 'var(--text-primary)',
                padding: '6px 10px',
                borderRadius: 'var(--radius-sm)',
                fontSize: '12px',
              }}
            >
              <option value="ALL">All Statuses</option>
              <option value="OPEN">Open</option>
              <option value="MITIGATING">Mitigating</option>
              <option value="ACKNOWLEDGED">Acknowledged</option>
              <option value="RESOLVED">Resolved</option>
            </select>
          </div>
        </div>

        {filteredIncidents.length === 0 ? (
          <div style={{ padding: '32px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '13px' }}>
            <CheckCircle size={28} color="#10b981" style={{ margin: '0 auto 8px auto', display: 'block' }} />
            No incidents matching current filters. All services operating normally.
          </div>
        ) : (
          <div style={{ overflowX: 'auto' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '13px' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid var(--border-color)', color: 'var(--text-secondary)', textAlign: 'left' }}>
                  <th style={{ padding: '10px 12px' }}>ID</th>
                  <th style={{ padding: '10px 12px' }}>Severity</th>
                  <th style={{ padding: '10px 12px' }}>Status</th>
                  <th style={{ padding: '10px 12px' }}>Title & Description</th>
                  <th style={{ padding: '10px 12px' }}>Detected At</th>
                  <th style={{ padding: '10px 12px', textAlign: 'right' }}>Actions</th>
                </tr>
              </thead>
              <tbody>
                {filteredIncidents.map((inc) => {
                  const sBadge = getSeverityBadge(inc.severity);
                  const stBadge = getStatusBadge(inc.status);
                  return (
                    <tr key={inc.id} style={{ borderBottom: '1px solid rgba(255,255,255,0.04)' }}>
                      <td style={{ padding: '12px', fontWeight: 600, color: 'var(--text-primary)' }}>#{inc.id}</td>
                      <td style={{ padding: '12px' }}>
                        <span
                          style={{
                            fontSize: '11px',
                            fontWeight: 600,
                            padding: '3px 8px',
                            borderRadius: '12px',
                            backgroundColor: sBadge.bg,
                            color: sBadge.color,
                            border: `1px solid ${sBadge.border}`,
                          }}
                        >
                          {inc.severity}
                        </span>
                      </td>
                      <td style={{ padding: '12px' }}>
                        <span
                          style={{
                            fontSize: '11px',
                            fontWeight: 600,
                            padding: '3px 8px',
                            borderRadius: '12px',
                            backgroundColor: stBadge.bg,
                            color: stBadge.color,
                          }}
                        >
                          {inc.status}
                        </span>
                      </td>
                      <td style={{ padding: '12px', maxWidth: '380px' }}>
                        <div style={{ fontWeight: 600, color: 'var(--text-primary)' }}>{inc.title}</div>
                        <div style={{ color: 'var(--text-secondary)', fontSize: '12px', marginTop: '2px' }}>
                          {inc.description}
                        </div>
                      </td>
                      <td style={{ padding: '12px', color: 'var(--text-muted)', whiteSpace: 'nowrap' }}>
                        {new Date(inc.createdAt).toLocaleString()}
                      </td>
                      <td style={{ padding: '12px', textAlign: 'right', whiteSpace: 'nowrap' }}>
                        <div style={{ display: 'flex', gap: '6px', justifyContent: 'flex-end' }}>
                          {inc.status === 'OPEN' && (
                            <button
                              onClick={() => handleAcknowledge(inc.id)}
                              style={{
                                backgroundColor: 'rgba(59, 130, 246, 0.15)',
                                color: '#60a5fa',
                                border: '1px solid rgba(59, 130, 246, 0.3)',
                                padding: '4px 8px',
                                borderRadius: '4px',
                                fontSize: '11px',
                                cursor: 'pointer',
                              }}
                            >
                              Acknowledge
                            </button>
                          )}
                          {inc.status !== 'RESOLVED' && (
                            <button
                              onClick={() => {
                                setResolvingIncident(inc);
                                setResolutionNotes('');
                              }}
                              style={{
                                backgroundColor: 'rgba(16, 185, 129, 0.15)',
                                color: '#34d399',
                                border: '1px solid rgba(16, 185, 129, 0.3)',
                                padding: '4px 8px',
                                borderRadius: '4px',
                                fontSize: '11px',
                                cursor: 'pointer',
                              }}
                            >
                              Resolve
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Anomalies Stream & Self-Healing History side-by-side or stacked */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(420px, 1fr))', gap: '20px' }}>
        {/* Anomalies Log */}
        <div style={{ backgroundColor: 'var(--bg-secondary)', padding: '20px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
          <h2 style={{ fontSize: '16px', fontWeight: 600, color: 'var(--text-primary)', marginBottom: '14px', display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Activity size={18} color="#6366f1" />
            Detected Telemetry Anomalies
          </h2>

          {anomalies.length === 0 ? (
            <div style={{ padding: '24px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '13px' }}>
              No recent anomalies detected for this website.
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '10px', maxHeight: '420px', overflowY: 'auto' }}>
              {anomalies.map((a) => {
                const sBadge = getSeverityBadge(a.severity);
                return (
                  <div
                    key={a.id}
                    style={{
                      backgroundColor: 'var(--bg-surface)',
                      padding: '12px',
                      borderRadius: 'var(--radius-sm)',
                      border: '1px solid var(--border-color)',
                      fontSize: '12px',
                    }}
                  >
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '6px' }}>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                        <span
                          style={{
                            fontSize: '10px',
                            fontWeight: 700,
                            padding: '2px 6px',
                            borderRadius: '4px',
                            backgroundColor: sBadge.bg,
                            color: sBadge.color,
                          }}
                        >
                          {a.severity}
                        </span>
                        <span style={{ fontWeight: 600, color: 'var(--text-primary)' }}>{a.category}</span>
                        <span style={{ color: 'var(--text-muted)' }}>({a.detectionSource})</span>
                      </div>
                      <span style={{ color: 'var(--text-muted)', fontSize: '11px' }}>
                        {new Date(a.detectedAt).toLocaleTimeString()}
                      </span>
                    </div>

                    <div style={{ color: 'var(--text-secondary)', marginBottom: '6px' }}>{a.explanation}</div>

                    <div style={{ display: 'flex', gap: '14px', color: 'var(--text-muted)', fontSize: '11px' }}>
                      <span>Observed: <strong>{a.observedMetric?.toFixed(2)}</strong></span>
                      <span>Baseline: <strong>{a.expectedBaseline?.toFixed(2)}</strong></span>
                      <span>Deviation: <strong>+{a.deviationPercent?.toFixed(1)}%</strong></span>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>

        {/* Self-Healing Executions */}
        <div style={{ backgroundColor: 'var(--bg-secondary)', padding: '20px', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
          <h2 style={{ fontSize: '16px', fontWeight: 600, color: 'var(--text-primary)', marginBottom: '14px', display: 'flex', alignItems: 'center', gap: '8px' }}>
            <ShieldCheck size={18} color="#10b981" />
            Autonomous Recovery Executions
          </h2>

          {recoveryHistory.length === 0 ? (
            <div style={{ padding: '24px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '13px' }}>
              No automated self-healing actions triggered yet.
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '10px', maxHeight: '420px', overflowY: 'auto' }}>
              {recoveryHistory.map((rec) => {
                const isSuccess = rec.status === 'SUCCEEDED';
                return (
                  <div
                    key={rec.id}
                    style={{
                      backgroundColor: 'var(--bg-surface)',
                      padding: '12px',
                      borderRadius: 'var(--radius-sm)',
                      border: '1px solid var(--border-color)',
                      fontSize: '12px',
                    }}
                  >
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '6px' }}>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                        <span
                          style={{
                            fontSize: '10px',
                            fontWeight: 700,
                            padding: '2px 6px',
                            borderRadius: '4px',
                            backgroundColor: isSuccess ? 'rgba(16, 185, 129, 0.2)' : 'rgba(239, 68, 68, 0.2)',
                            color: isSuccess ? '#10b981' : '#ef4444',
                          }}
                        >
                          {rec.status}
                        </span>
                        <span style={{ fontWeight: 600, color: 'var(--text-primary)' }}>{rec.actionType}</span>
                      </div>
                      <span style={{ color: 'var(--text-muted)', fontSize: '11px' }}>
                        {new Date(rec.startedAt).toLocaleTimeString()}
                      </span>
                    </div>

                    <div style={{ color: 'var(--text-secondary)', marginBottom: '4px' }}>
                      {rec.executionDetails || rec.failureReason || 'Executed policy recovery action'}
                    </div>

                    <div style={{ color: 'var(--text-muted)', fontSize: '11px' }}>
                      Trigger Reason: {rec.triggerReason}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>

      {/* Resolve Incident Modal */}
      {resolvingIncident && (
        <Modal
          isOpen={!!resolvingIncident}
          onClose={() => setResolvingIncident(null)}
          title={`Resolve Incident #${resolvingIncident.id}`}
        >
          <form onSubmit={handleResolveSubmit} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
            <div>
              <p style={{ color: 'var(--text-secondary)', fontSize: '13px', marginBottom: '12px' }}>
                Please specify verification notes explaining the remediation or manual inspection performed.
              </p>
              <textarea
                value={resolutionNotes}
                onChange={(e) => setResolutionNotes(e.target.value)}
                placeholder="e.g. Backend restarted manually and latency normalized below 100ms baseline."
                rows={3}
                style={{
                  width: '100%',
                  backgroundColor: 'var(--bg-surface)',
                  border: '1px solid var(--border-color)',
                  color: 'var(--text-primary)',
                  padding: '10px',
                  borderRadius: 'var(--radius-sm)',
                  fontSize: '13px',
                }}
              />
            </div>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
              <button
                type="button"
                onClick={() => setResolvingIncident(null)}
                style={{
                  backgroundColor: 'transparent',
                  color: 'var(--text-secondary)',
                  border: '1px solid var(--border-color)',
                  padding: '8px 14px',
                  borderRadius: 'var(--radius-sm)',
                  cursor: 'pointer',
                  fontSize: '13px',
                }}
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={submittingResolution}
                style={{
                  backgroundColor: 'var(--success)',
                  color: '#fff',
                  border: 'none',
                  padding: '8px 16px',
                  borderRadius: 'var(--radius-sm)',
                  cursor: submittingResolution ? 'not-allowed' : 'pointer',
                  fontSize: '13px',
                  fontWeight: 600,
                }}
              >
                {submittingResolution ? 'Resolving...' : 'Confirm Resolution'}
              </button>
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
};

export default Anomalies;
